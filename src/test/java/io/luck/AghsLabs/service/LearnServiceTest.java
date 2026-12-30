package io.luck.AghsLabs.service;

import io.luck.AghsLabs.model.Enums.GameMode;
import io.luck.AghsLabs.model.dtos.PlayerOverviewDtos.MatchResult;
import io.luck.AghsLabs.model.entity.Hero;
import io.luck.AghsLabs.model.entity.Patch;
import io.luck.AghsLabs.model.entity.ProMatchPlayer;
import io.luck.AghsLabs.model.entity.ProPlayer;
import io.luck.AghsLabs.providers.opendota.exception.OpenDotaException;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaMatchPlayer;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerMatchCandidate;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerMatchDetails;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaPlayerMatchDataService;
import io.luck.AghsLabs.repository.PatchRepository;
import io.luck.AghsLabs.repository.ProMatchPlayerRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.LongStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class LearnServiceTest {

    private final ProMatchPlayerRepository entries = mock(ProMatchPlayerRepository.class);
    private final OpenDotaPlayerMatchDataService matches = mock(OpenDotaPlayerMatchDataService.class);
    private final PatchRepository patches = mock(PatchRepository.class);
    private final HeroService heroes = mock(HeroService.class);
    private final LearnService service =
            new LearnService(entries, matches, patches, heroes, new MatchPairingService());

    @Test
    void numbersOfTheProComeFromTheMatch() {
        var stored = List.of(entry(10L));
        when(entries.findNewestByPosition(1, PageRequest.of(0, 6))).thenReturn(stored);
        when(matches.getMatchDetails(10L)).thenReturn(details(10L));

        var result = service.getProMatchesByPosition(1).getFirst();

        assertEquals(1, result.position());
        assertEquals("Persona", result.player().personaName());
        assertTrue(result.player().pro());
        assertEquals(10L, result.match().matchId());
        assertEquals("Axe", result.match().hero().localizedName());
        assertEquals(MatchResult.WIN, result.match().result());
        assertEquals(GameMode.ALL_DRAFT, result.match().gameMode());
        assertEquals(6.0, result.match().kda());
        assertEquals(1800, result.match().durationSeconds());
        assertEquals(700, result.match().goldPerMinute());
    }

    @Test
    void matchesThatCannotBeLoadedAreLeftOutAndTheOrderIsKept() {
        var stored = List.of(entry(12L), entry(11L), entry(10L));
        when(entries.findNewestByHero(2L, PageRequest.of(0, 6))).thenReturn(stored);
        when(matches.getMatchDetails(12L)).thenReturn(details(12L));
        when(matches.getMatchDetails(11L)).thenThrow(new OpenDotaException("down", HttpStatus.BAD_GATEWAY));
        when(matches.getMatchDetails(10L)).thenReturn(details(10L));

        assertEquals(List.of(12L, 10L),
                service.getProMatchesByHero(2L).stream().map(found -> found.match().matchId()).toList());
    }

    @Test
    void playerMatchesOfTheLatestPatchAreFilteredLimitedAndMapped() {
        storePatches(61, 60);
        var hero = Hero.builder().id(2L).localizedName("Axe").build();
        when(heroes.getAllById(Set.of(2L))).thenReturn(List.of(hero));
        var turbo = candidate(99L).lobbyType(0).gameMode(23).build();
        var abandoned = candidate(98L).leaverStatus(2).build();
        var unranked = candidate(97L).lobbyType(0).gameMode(22).build();
        var ranked = LongStream.range(0, 25).mapToObj(id -> candidate(50 - id).build());
        when(matches.getPlayerHeroMatches(1L, 2L, 61, 50)).thenReturn(Stream.concat(
                Stream.of(turbo, abandoned, unranked), ranked).toList());

        var result = service.getPlayerMatches(1L, 2L);

        assertEquals("7.61", result.patch());
        assertFalse(result.olderPatch());
        assertEquals(20, result.matches().size());
        var newest = result.matches().getFirst();
        assertEquals(97L, newest.matchId());
        assertEquals(128, newest.playerSlot());
        assertEquals("Axe", newest.hero().localizedName());
        assertEquals(MatchResult.WIN, newest.result());
        verify(matches, never()).getPlayerHeroMatches(anyLong(), anyLong(), eq(60), anyInt());
    }

    @Test
    void thePreviousPatchIsUsedWhenTheLatestHasNoUsableMatch() {
        storePatches(61, 60);
        when(matches.getPlayerHeroMatches(1L, 2L, 61, 50))
                .thenReturn(List.of(candidate(99L).lobbyType(0).gameMode(23).build()));
        when(matches.getPlayerHeroMatches(1L, 2L, 60, 50)).thenReturn(List.of(candidate(10L).build()));

        var result = service.getPlayerMatches(1L, 2L);

        assertEquals("7.60", result.patch());
        assertTrue(result.olderPatch());
        assertEquals(10L, result.matches().getFirst().matchId());
    }

    @Test
    void noMatchesOnEitherPatchNamesTheLatest() {
        storePatches(61, 60);

        var result = service.getPlayerMatches(1L, 2L);

        assertEquals("7.61", result.patch());
        assertFalse(result.olderPatch());
        assertTrue(result.matches().isEmpty());
        verify(matches).getPlayerHeroMatches(1L, 2L, 60, 50);
    }

    @Test
    void aSinglePatchHasNoFallbackAndNoPatchMakesNoCall() {
        storePatches(61);
        assertEquals("7.61", service.getPlayerMatches(1L, 2L).patch());
        verify(matches).getPlayerHeroMatches(1L, 2L, 61, 50);

        var unused = mock(OpenDotaPlayerMatchDataService.class);
        var withoutPatches = new LearnService(entries, unused, mock(PatchRepository.class), heroes,
                new MatchPairingService()).getPlayerMatches(1L, 2L);
        assertNull(withoutPatches.patch());
        assertTrue(withoutPatches.matches().isEmpty());
        verifyNoInteractions(unused);
    }

    @Test
    void aFailedCallIsNotReportedAsNoMatches() {
        storePatches(61, 60);
        when(matches.getPlayerHeroMatches(any(), anyLong(), eq(61), anyInt()))
                .thenThrow(new OpenDotaException("down", HttpStatus.BAD_GATEWAY));

        assertThrows(OpenDotaException.class, () -> service.getPlayerMatches(1L, 2L));
    }

    private void storePatches(int... ids) {
        when(patches.findTop2ByOrderByIdDesc()).thenReturn(Arrays.stream(ids)
                .mapToObj(id -> Patch.builder().id(id).name("7." + id).build()).toList());
    }

    private static OpenDotaPlayerMatchCandidate.OpenDotaPlayerMatchCandidateBuilder candidate(Long matchId) {
        return OpenDotaPlayerMatchCandidate.builder().matchId(matchId).heroId(2L).playerSlot(128)
                .radiantWin(false).duration(1_800).startTime(100L).lobbyType(7).gameMode(22).leaverStatus(0);
    }

    private static ProMatchPlayer entry(Long matchId) {
        var pro = new ProPlayer();
        pro.setAccountId(1L);
        pro.setPersonaName("Persona");
        var hero = Hero.builder().id(2L).localizedName("Axe").build();
        var entry = mock(ProMatchPlayer.class);
        when(entry.getId()).thenReturn(new ProMatchPlayer.Key(matchId, 1L));
        when(entry.getHeroId()).thenReturn(2L);
        when(entry.getPosition()).thenReturn(1);
        when(entry.getProPlayer()).thenReturn(pro);
        when(entry.getHero()).thenReturn(hero);
        return entry;
    }

    private static OpenDotaPlayerMatchDetails details(Long matchId) {
        var other = OpenDotaMatchPlayer.builder().accountId(9L).playerSlot(0).heroId(5L).build();
        var pro = OpenDotaMatchPlayer.builder().accountId(1L).playerSlot(128).heroId(2L)
                .kills(5).deaths(2).assists(7).goldPerMin(700).build();
        return OpenDotaPlayerMatchDetails.builder().matchId(matchId).radiantWin(false).duration(1800L)
                .gameMode(22).startTime(100L).players(List.of(other, pro)).build();
    }
}
