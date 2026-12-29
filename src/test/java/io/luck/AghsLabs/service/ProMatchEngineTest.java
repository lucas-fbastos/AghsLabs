package io.luck.AghsLabs.service;

import io.luck.AghsLabs.config.ProMatchEngineProperties;
import io.luck.AghsLabs.model.Enums.MatchRequestStatus;
import io.luck.AghsLabs.model.dtos.MatchRequestStatusResponse;
import io.luck.AghsLabs.model.entity.ProPlayer;
import io.luck.AghsLabs.providers.opendota.exception.OpenDotaException;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerMatchCandidate;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerMatchDetails;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaPlayerMatchDataService;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaQuota;
import io.luck.AghsLabs.repository.MatchRequestRepository;
import io.luck.AghsLabs.repository.ProPlayerRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpStatus;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProMatchEngineTest {

    private static final int CORE = 1;
    private static final int SUPPORT = 2;

    private final DbService dbService = mock(DbService.class);
    private final ProPlayerRepository players = mock(ProPlayerRepository.class);
    private final MatchRequestRepository requests = mock(MatchRequestRepository.class);
    private final OpenDotaPlayerMatchDataService matches = mock(OpenDotaPlayerMatchDataService.class);
    private final MatchService matchService = mock(MatchService.class);
    private final ProMatchService proMatches = mock(ProMatchService.class);
    private final OpenDotaQuota quota = mock(OpenDotaQuota.class);
    private final ProMatchEngineProperties properties = ProMatchEngineProperties.builder()
            .playersPerPosition(1).matchesPerPlayer(2).winsChecked(20).maxMatchAgeDays(30)
            .enabled(true)
            .maxParseRequests(2).parsePollInterval(Duration.ofMinutes(1)).parseMaxPolls(3)
            .unitsPerMinute(30).reservedPerMinute(25).reservedPerDay(1000)
            .build();
    private final ProMatchEngine engine = new ProMatchEngine(dbService, players, requests, matches,
            matchService, proMatches, new OpenDotaPacer(quota, properties, duration -> {}), properties);

    @BeforeEach
    void everyMatchIsParsed() {
        when(matches.getMatchDetails(anyLong())).thenAnswer(call -> details(call.getArgument(0), 22));
    }

    @Test
    void playersAreSeededEvenWhenCollectingIsTurnedOff() {
        var off = new ProMatchEngine(dbService, players, requests, matches, matchService, proMatches,
                mock(OpenDotaPacer.class), properties.toBuilder().enabled(false).build());

        off.run();

        verify(dbService).seedProPlayers();
        verifyNoInteractions(players, matches);
    }

    @Test
    void storedPlayersAreNeverChanged() {
        ranked(player(1L, CORE));
        wins(1L, win(10L, 1));

        engine.run();

        verify(players, never()).save(any());
        verify(players, never()).saveAll(any());
    }

    @Test
    void bestRankedPlayerOfAPositionIsUsedFirst() {
        ranked(player(1L, CORE), player(2L, CORE), player(3L, CORE));
        wins(1L, win(10L, 1), win(11L, 1), win(12L, 1));
        wins(2L, win(20L, 1));
        wins(3L, win(30L, 3));

        engine.run();

        verifyStored(10L, 11L, 30L);
        verify(matches, never()).getMatchDetails(12L);
        verify(matches, never()).getMatchDetails(20L);
    }

    @Test
    void stopsLookingOnceEveryPositionIsFull() {
        ranked(player(1L, CORE), player(2L, CORE), player(3L, CORE), player(4L, SUPPORT), player(5L, SUPPORT),
                player(6L, CORE));
        wins(1L, win(10L, 1));
        wins(2L, win(20L, 2));
        wins(3L, win(30L, 3));
        wins(4L, win(40L, 3));
        wins(5L, win(50L, 1));

        engine.run();

        verifyStored(10L, 20L, 30L, 40L, 50L);
        verify(matches, never()).getRecentWins(eq(6L), anyInt(), anyInt());
    }

    @ParameterizedTest
    @CsvSource({"1,1,1", "1,2,2", "4,2,2", "1,3,3", "3,3,3", "2,3,4", "2,1,5", "2,2,", "1,4,", "1,,", "0,1,", ",1,"})
    void positionComesFromRoleAndLane(Integer role, Integer lane, Integer position) {
        assertEquals(position, ProMatchEngine.positionOf(player(1L, role), List.of(win(10L, lane))));
    }

    @Test
    void mostPlayedLaneDecidesThenTheNewest() {
        var core = player(1L, CORE);

        assertEquals(3, ProMatchEngine.positionOf(core, List.of(win(1L, 1), win(2L, 3), win(3L, 3))));
        assertEquals(2, ProMatchEngine.positionOf(core, List.of(win(1L, 2), win(2L, 3))));
        assertNull(ProMatchEngine.positionOf(core, List.of()));
    }

    @Test
    void onlyRankedAndTournamentLobbiesAreUsed() {
        ranked(player(1L, CORE));
        wins(1L, win(10L, 0, 1, 22), win(11L, 7, 1, 22), win(12L, 9, 1, 22), win(13L, 1, 1, 22));

        engine.run();

        verifyStored(11L, 13L);
        verify(matches, never()).getMatchDetails(10L);
        verify(matches, never()).getMatchDetails(12L);
    }

    @Test
    void storedMatchesAreNotFetched() {
        ranked(player(1L, CORE));
        wins(1L, win(10L, 1), win(11L, 1));
        when(proMatches.isStored(10L)).thenReturn(true);

        engine.run();

        verify(matches, never()).getMatchDetails(10L);
        verifyStored(11L);
    }

    @Test
    void outdatedCachedDetailsAreRefreshed() {
        ranked(player(1L, CORE));
        wins(1L, win(10L, 1));
        when(matches.getMatchDetails(10L)).thenReturn(details(10L, null));
        when(matches.refreshMatchDetails(10L)).thenReturn(details(10L, 22));

        engine.run();

        verifyStored(10L);
    }

    @Test
    void unparsedMatchesAreRequestedAndStoredOnceParsed() {
        ranked(player(1L, CORE));
        wins(1L, win(10L, 7, 1, null), win(11L, 7, 1, null));
        status(10L, MatchRequestStatus.PENDING, MatchRequestStatus.COMPLETED);
        status(11L, MatchRequestStatus.FAILED);

        engine.run();

        verify(matchService).requestMatch(10L);
        verify(matchService).requestMatch(11L);
        verify(matchService, times(2)).getMatchRequestStatus(10L);
        verify(matchService, times(1)).getMatchRequestStatus(11L);
        verifyStored(10L);
        verify(proMatches, times(1)).save(any());
    }

    @Test
    void slowParsesAreLeftForTheNextRun() {
        ranked(player(1L, CORE));
        wins(1L, win(10L, 7, 1, null));
        status(10L, MatchRequestStatus.PENDING);

        engine.run();

        verify(matchService, times(3)).getMatchRequestStatus(10L);
        verify(proMatches, never()).save(any());
    }

    @Test
    void parseRequestsAreLimitedAndNeverRepeated() {
        ranked(player(1L, CORE), player(2L, SUPPORT));
        wins(1L, win(10L, 7, null, null), win(11L, 7, 1, null), win(12L, 7, 1, 22));
        wins(2L, win(20L, 7, 3, null), win(21L, 7, 3, null));
        when(requests.existsById(10L)).thenReturn(true);
        status(11L, MatchRequestStatus.FAILED);
        status(20L, MatchRequestStatus.FAILED);

        engine.run();

        verify(matchService, never()).requestMatch(10L);
        verify(matchService).requestMatch(11L);
        verify(matchService).requestMatch(20L);
        verify(matchService, never()).requestMatch(21L);
    }

    @Test
    void oneFailureDoesNotStopTheRun() {
        doThrow(new OpenDotaException("down", HttpStatus.SERVICE_UNAVAILABLE)).when(dbService).seedProPlayers();
        ranked(player(1L, CORE), player(2L, CORE));
        when(matches.getRecentWins(eq(1L), anyInt(), anyInt()))
                .thenThrow(new OpenDotaException("down", HttpStatus.SERVICE_UNAVAILABLE));
        wins(2L, win(20L, 1), win(21L, 1));
        when(matches.getMatchDetails(20L)).thenThrow(new OpenDotaException("gone", HttpStatus.NOT_FOUND));

        engine.run();

        verifyStored(21L);
    }

    @Test
    void nextRunContinuesWhenTheBudgetEndedHalfway() {
        ranked(player(1L, CORE));
        wins(1L, win(10L, 1), win(11L, 1));
        when(quota.dayBelow(1001)).thenReturn(false, false, true);

        engine.run();

        verifyStored(10L);
        verify(matches, never()).getMatchDetails(11L);

        when(quota.dayBelow(1001)).thenReturn(false);
        when(proMatches.isStored(10L)).thenReturn(true);
        engine.run();

        verifyStored(11L);
    }

    private void ranked(ProPlayer... bestFirst) {
        when(players.findByLeaderboardRankNotNullOrderByLeaderboardRankAscAccountIdAsc())
                .thenReturn(Arrays.asList(bestFirst));
    }

    private void wins(Long playerId, OpenDotaPlayerMatchCandidate... newestFirst) {
        when(matches.getRecentWins(playerId, 20, 30)).thenReturn(Arrays.asList(newestFirst));
    }

    private void status(Long matchId, MatchRequestStatus first, MatchRequestStatus... next) {
        when(matchService.getMatchRequestStatus(matchId)).thenReturn(
                new MatchRequestStatusResponse(matchId, first),
                Arrays.stream(next).map(status -> new MatchRequestStatusResponse(matchId, status))
                        .toArray(MatchRequestStatusResponse[]::new));
    }

    private void verifyStored(Long... matchIds) {
        for (Long matchId : matchIds) {
            verify(proMatches).save(argThat(match ->
                    match != null && matchId.equals(match.matchId()) && match.isParsed()));
        }
    }

    private static OpenDotaPlayerMatchDetails details(Long matchId, Integer version) {
        return OpenDotaPlayerMatchDetails.builder().matchId(matchId).version(version).build();
    }

    private static OpenDotaPlayerMatchCandidate win(Long matchId, Integer lane) {
        return win(matchId, 7, lane, 22);
    }

    private static OpenDotaPlayerMatchCandidate win(Long matchId, Integer lobby, Integer lane, Integer version) {
        return OpenDotaPlayerMatchCandidate.builder()
                .matchId(matchId).lobbyType(lobby).laneRole(lane).version(version).build();
    }

    private static ProPlayer player(Long accountId, Integer role) {
        var player = new ProPlayer();
        player.setAccountId(accountId);
        player.setPlayerRole(role);
        return player;
    }
}
