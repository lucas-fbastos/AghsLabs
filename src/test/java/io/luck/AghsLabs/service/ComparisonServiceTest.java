package io.luck.AghsLabs.service;

import io.luck.AghsLabs.model.entity.Player;
import io.luck.AghsLabs.model.entity.ProPlayer;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerMatchCandidate;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaPlayerMatchDataService;
import io.luck.AghsLabs.repository.ProPlayerRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ComparisonServiceTest {

    private final PlayerService playerService = mock(PlayerService.class);
    private final ProPlayerRepository proPlayerRepository = mock(ProPlayerRepository.class);
    private final OpenDotaPlayerMatchDataService matchDataService = mock(OpenDotaPlayerMatchDataService.class);
    private final ComparisonService service = new ComparisonService(
            playerService, mock(HeroService.class), mock(ItemService.class),
            proPlayerRepository, matchDataService, new MatchPairingService());

    @BeforeEach
    void setUpPlayers() {
        when(playerService.getPlayerById(1L)).thenReturn(player(1L, "Me"));
        when(playerService.getPlayerById(2L)).thenReturn(player(2L, "Other"));
        when(matchDataService.getPlayerMatches(1L, 30)).thenReturn(List.of(match(10L, 0)));
        when(matchDataService.getPlayerMatches(2L, 30)).thenReturn(List.of(match(20L, 128)));
    }

    @Test
    void twoNonProPlayersCanBeCompared() {
        when(proPlayerRepository.findAllById(Set.of(1L, 2L))).thenReturn(List.of());

        var result = service.getOverview(1L, 2L, 30, 10);

        assertFalse(result.leftPlayer().pro());
        assertFalse(result.rightPlayer().pro());
        assertNull(result.rightPlayer().teamName());
        assertEquals("Other", result.rightPlayer().personaName());
        assertEquals(1, result.pairs().size());
        assertTrue(result.pairs().getFirst().deepComparisonAvailable());
    }

    @Test
    void professionalOpponentIsStillMarkedAsPro() {
        var pro = new ProPlayer();
        pro.setAccountId(2L);
        pro.setTeamName("Team");
        when(proPlayerRepository.findAllById(Set.of(1L, 2L))).thenReturn(List.of(pro));

        var result = service.getOverview(1L, 2L, 30, 10);

        assertFalse(result.leftPlayer().pro());
        assertTrue(result.rightPlayer().pro());
        assertEquals("Team", result.rightPlayer().teamName());
    }

    @Test
    void profilesNeedNoMatches() {
        var pro = new ProPlayer();
        pro.setAccountId(2L);
        pro.setTeamName("Team");
        when(proPlayerRepository.findAllById(Set.of(1L, 2L))).thenReturn(List.of(pro));

        var result = service.getProfiles(1L, 2L);

        assertEquals("Me", result.left().personaName());
        assertFalse(result.left().pro());
        assertEquals("Team", result.right().teamName());
        verifyNoInteractions(matchDataService);
    }

    private Player player(Long accountId, String name) {
        return Player.builder().accountId(accountId).personaName(name).build();
    }

    private OpenDotaPlayerMatchCandidate match(Long matchId, Integer slot) {
        return OpenDotaPlayerMatchCandidate.builder()
                .matchId(matchId).playerSlot(slot).heroId(7L).radiantWin(true)
                .duration(1_800).startTime(1_700_000_000L).build();
    }
}
