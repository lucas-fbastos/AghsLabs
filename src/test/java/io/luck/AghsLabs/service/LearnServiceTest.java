package io.luck.AghsLabs.service;

import io.luck.AghsLabs.model.Enums.GameMode;
import io.luck.AghsLabs.model.dtos.PlayerOverviewDtos.MatchResult;
import io.luck.AghsLabs.model.entity.Hero;
import io.luck.AghsLabs.model.entity.ProMatchPlayer;
import io.luck.AghsLabs.model.entity.ProPlayer;
import io.luck.AghsLabs.providers.opendota.exception.OpenDotaException;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaMatchPlayer;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerMatchDetails;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaPlayerMatchDataService;
import io.luck.AghsLabs.repository.ProMatchPlayerRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LearnServiceTest {

    private final ProMatchPlayerRepository entries = mock(ProMatchPlayerRepository.class);
    private final OpenDotaPlayerMatchDataService matches = mock(OpenDotaPlayerMatchDataService.class);
    private final LearnService service = new LearnService(entries, matches, new PlayerStatsCalculator());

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
