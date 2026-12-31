package io.luck.AghsLabs.service;

import io.luck.AghsLabs.config.LearnProperties;
import io.luck.AghsLabs.exception.QuotaReservedException;
import io.luck.AghsLabs.model.LearnCursor;
import io.luck.AghsLabs.model.ProWinFilter;
import io.luck.AghsLabs.model.entity.ProMatch;
import io.luck.AghsLabs.model.entity.ProMatchPlayer;
import io.luck.AghsLabs.providers.opendota.exception.OpenDotaException;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerMatchCandidate;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerMatchDetails;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaPlayerMatchDataService;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaQuota;
import io.luck.AghsLabs.repository.ProMatchPlayerRepository;
import io.luck.AghsLabs.repository.ProMatchRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.util.List;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class OlderProWinsServiceTest {

    private static final ProWinFilter MID = new ProWinFilter(2, 0, 7);
    private static final LearnCursor.OnOpenDota START = LearnCursor.FIRST_ON_OPENDOTA;

    private final OpenDotaPlayerMatchDataService openDota = mock(OpenDotaPlayerMatchDataService.class);
    private final ProMatchService proMatches = mock(ProMatchService.class);
    private final ProMatchRepository stored = mock(ProMatchRepository.class);
    private final ProMatchPlayerRepository entries = mock(ProMatchPlayerRepository.class);
    private final OpenDotaQuota quota = mock(OpenDotaQuota.class);
    private final OlderProWinsService service = new OlderProWinsService(
            openDota, proMatches, stored, entries, quota, new LearnProperties(15, 300));

    @BeforeEach
    void loadAnyMatch() {
        when(openDota.getMatchDetails(any())).thenAnswer(call -> details(call.getArgument(0), 22));
    }

    @Test
    void onlyNewParsedProWinsInTheRightLaneAreStored() {
        wins(win(9).build(), win(8).version(null).build(), win(7).lobbyType(0).build(), win(6).laneRole(1).build(),
                win(5).laneRole(null).build(), win(4).build(), win(3).build());
        when(stored.findAllById(any())).thenReturn(List.of(new ProMatch(4L, Instant.EPOCH)));
        var entry = new ProMatchPlayer(9L, 7L, 1L, 2);
        when(entries.findByMatches(List.of(9L, 3L), 2, 0, 7)).thenReturn(List.of(entry));

        var found = service.find(MID, START);

        assertEquals(List.of(entry), found.entries());
        assertNull(found.next());
        verify(proMatches).save(details(9L, 22));
        verify(proMatches).save(details(3L, 22));
    }

    @Test
    void anotherBatchIsTriedOnceWhenNoWinHasThePosition() {
        wins(LongStream.rangeClosed(1, 20).mapToObj(id -> win(id).build()).toArray(OpenDotaPlayerMatchCandidate[]::new));

        var found = service.find(MID, START);

        assertTrue(found.entries().isEmpty());
        assertEquals(new LearnCursor.OnOpenDota(9), found.next());
        verify(openDota).getMatchDetails(9L);
        verify(openDota, never()).getMatchDetails(8L);
    }

    @Test
    void theNextPageStartsAfterTheCursor() {
        wins(win(3).build(), win(2).build(), win(1).build());

        service.find(MID, new LearnCursor.OnOpenDota(2));

        verify(openDota).getMatchDetails(1L);
        verify(openDota, never()).getMatchDetails(2L);
    }

    @Test
    void aCachedUnparsedMatchIsLoadedAgain() {
        wins(win(9).build());
        when(openDota.getMatchDetails(9L)).thenReturn(details(9L, null));
        when(openDota.refreshMatchDetails(9L)).thenReturn(details(9L, 22));

        service.find(MID, START);

        verify(proMatches).save(details(9L, 22));
    }

    @Test
    void oneFailureOrAMatchStoredMeanwhileDoesNotStopTheRest() {
        wins(win(9).build(), win(8).build());
        when(openDota.getMatchDetails(9L)).thenThrow(new OpenDotaException("down", HttpStatus.BAD_GATEWAY));
        when(proMatches.save(any())).thenThrow(new DataIntegrityViolationException("duplicate"));
        var entry = new ProMatchPlayer(8L, 7L, 1L, 2);
        when(entries.findByMatches(List.of(9L, 8L), 2, 0, 7)).thenReturn(List.of(entry));

        assertEquals(List.of(entry), service.find(MID, START).entries());
    }

    @Test
    void anOutageIsNotReportedAsNoMoreWins() {
        wins(win(9).build(), win(8).build());
        when(openDota.getMatchDetails(any())).thenThrow(new OpenDotaException("down", HttpStatus.BAD_GATEWAY));

        assertThrows(OpenDotaException.class, () -> service.find(MID, START));
    }

    @Test
    void nothingIsAskedWhenTheQuotaIsLow() {
        when(quota.dayBelow(300)).thenReturn(true);

        assertThrows(QuotaReservedException.class, () -> service.find(MID, START));
        verifyNoInteractions(openDota);
    }

    private void wins(OpenDotaPlayerMatchCandidate... wins) {
        when(openDota.getWins(anyLong(), anyLong(), anyInt())).thenReturn(List.of(wins));
    }

    private static OpenDotaPlayerMatchCandidate.OpenDotaPlayerMatchCandidateBuilder win(long matchId) {
        return OpenDotaPlayerMatchCandidate.builder().matchId(matchId).version(22).lobbyType(7).laneRole(2);
    }

    private static OpenDotaPlayerMatchDetails details(Long matchId, Integer version) {
        return OpenDotaPlayerMatchDetails.builder().matchId(matchId).version(version).build();
    }
}
