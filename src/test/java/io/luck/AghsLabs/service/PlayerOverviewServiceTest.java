package io.luck.AghsLabs.service;

import io.luck.AghsLabs.config.CacheConfig;
import io.luck.AghsLabs.exception.ResourceNotFoundException;
import io.luck.AghsLabs.model.dtos.PlayerOverviewDtos.HeroSummary;
import io.luck.AghsLabs.model.dtos.PlayerOverviewDtos.Lifetime;
import io.luck.AghsLabs.model.entity.Hero;
import io.luck.AghsLabs.model.entity.Player;
import io.luck.AghsLabs.model.entity.ProPlayer;
import io.luck.AghsLabs.providers.opendota.exception.OpenDotaException;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerMatchCandidate;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerRatio;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaPlayerMatchDataService;
import io.luck.AghsLabs.repository.ProPlayerRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClientException;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PlayerOverviewServiceTest {

    private final PlayerService playerService = mock(PlayerService.class);
    private final HeroService heroService = mock(HeroService.class);
    private final ProPlayerRepository proPlayerRepository = mock(ProPlayerRepository.class);
    private final OpenDotaPlayerMatchDataService matchDataService = mock(OpenDotaPlayerMatchDataService.class);
    private final PlayerOverviewService service = new PlayerOverviewService(
            playerService, heroService, proPlayerRepository, matchDataService, new PlayerStatsCalculator());

    @BeforeEach
    void setUpKnownPlayer() {
        when(playerService.getPlayerById(42L)).thenReturn(Player.builder()
                .accountId(42L).personaName("Persona").name("Name").avatarImageFull("avatar")
                .profileURL("profile").locCountryCode("PH").rankTier(80).leaderboardRank(321).build());
        when(proPlayerRepository.findById(42L)).thenReturn(Optional.empty());
        when(matchDataService.getAllModesPlayerMatches(42L, 100)).thenReturn(List.of(match(2L, 7L), match(1L, 0L)));
        when(matchDataService.getAllModesPlayerRatio(42L)).thenReturn(new OpenDotaPlayerRatio("3", "1"));
        when(heroService.getAllById(Set.of(7L))).thenReturn(List.of(
                Hero.builder().id(7L).localizedName("Earthshaker").image("/es.png").build()));
    }

    @Test
    void overviewCombinesPlayerLifetimeAndHeroes() {
        var result = service.getOverview(42L, 20);

        var player = result.player();
        assertEquals(42L, player.accountId());
        assertEquals("Persona", player.personaName());
        assertEquals("Name", player.name());
        assertEquals("avatar", player.avatarFull());
        assertEquals("profile", player.profileUrl());
        assertEquals("PH", player.countryCode());
        assertEquals(80, player.rankTier());
        assertEquals(321, player.leaderboardRank());
        assertFalse(player.pro());
        assertNull(player.teamName());
        assertEquals(new Lifetime(3, 1, 0.75), result.lifetime());
        assertEquals(new HeroSummary(7L, "Earthshaker", "/es.png"), result.matches().getFirst().hero());
    }

    @Test
    void proPlayerHasTeam() {
        var pro = new ProPlayer();
        pro.setTeamName("Neon Esports");
        pro.setTeamTag("neon");
        when(proPlayerRepository.findById(42L)).thenReturn(Optional.of(pro));

        var player = service.getOverview(42L, 20).player();

        assertTrue(player.pro());
        assertEquals("Neon Esports", player.teamName());
        assertEquals("neon", player.teamTag());
    }

    @Test
    void accountWithoutNameAvatarAndMatchesIsNotFound() {
        when(playerService.getPlayerById(42L)).thenReturn(Player.builder().accountId(42L).build());
        when(matchDataService.getAllModesPlayerMatches(42L, 100)).thenReturn(List.of());

        assertThrows(ResourceNotFoundException.class, () -> service.getOverview(42L, 20));
    }

    @Test
    void anyTraceOfTheAccountIsEnoughToBeFound() {
        when(playerService.getPlayerById(42L)).thenReturn(Player.builder().accountId(42L).build());
        assertEquals(2, service.getOverview(42L, 20).windowMatches());

        when(matchDataService.getAllModesPlayerMatches(42L, 100)).thenReturn(List.of());
        when(playerService.getPlayerById(42L)).thenReturn(Player.builder().personaName("Persona").build());
        assertEquals(42L, service.getOverview(42L, 20).player().accountId());

        when(playerService.getPlayerById(42L)).thenReturn(Player.builder().avatarImageFull("avatar").build());
        assertEquals(0, service.getOverview(42L, 20).windowMatches());
    }

    @Test
    void knownPlayerWithoutPublicMatchesHasNoStats() {
        when(matchDataService.getAllModesPlayerMatches(42L, 100)).thenReturn(null);

        var result = service.getOverview(42L, 20);

        assertEquals(0, result.windowMatches());
        assertEquals(List.of(), result.matches());
        assertNull(result.currentStreak());
        assertEquals(new Lifetime(3, 1, 0.75), result.lifetime());
    }

    @Test
    void lifetimeFailuresLeaveTheRestOfThePage() {
        assertNoLifetime(provider -> when(provider.getAllModesPlayerRatio(42L))
                .thenThrow(new OpenDotaException("down", HttpStatus.SERVICE_UNAVAILABLE)));
    }

    @Test
    void unreadableLifetimeResponsesLeaveTheRestOfThePage() {
        assertNoLifetime(provider -> when(provider.getAllModesPlayerRatio(42L))
                .thenThrow(new RestClientException("unreadable")));
    }

    @Test
    void unusableLifetimeValuesLeaveTheRestOfThePage() {
        assertNoLifetime(provider -> when(provider.getAllModesPlayerRatio(42L))
                .thenReturn(new OpenDotaPlayerRatio("many", "1")));
        assertNoLifetime(provider -> when(provider.getAllModesPlayerRatio(42L))
                .thenReturn(new OpenDotaPlayerRatio(null, null)));
        assertNoLifetime(provider -> when(provider.getAllModesPlayerRatio(42L)).thenReturn(null));
    }

    @Test
    void profileAndMatchFailuresArePassedOn() {
        when(matchDataService.getAllModesPlayerMatches(42L, 100))
                .thenThrow(new OpenDotaException("down", HttpStatus.SERVICE_UNAVAILABLE));
        assertThrows(OpenDotaException.class, () -> service.getOverview(42L, 20));

        when(playerService.getPlayerById(42L)).thenThrow(new ResourceNotFoundException("missing"));
        assertThrows(ResourceNotFoundException.class, () -> service.getOverview(42L, 20));
    }

    @Test
    void overviewIsCachedPerPlayerAndMatchLimit() {
        withCaching(cached -> {
            assertSame(cached.getOverview(42L, 20), cached.getOverview(42L, 20));
            assertEquals(1, cached.getOverview(42L, 1).matches().size());
            verify(playerService, times(2)).getPlayerById(42L);
        });
    }

    @Test
    void overviewWithoutLifetimeIsNotCached() {
        when(matchDataService.getAllModesPlayerRatio(42L)).thenReturn(null, new OpenDotaPlayerRatio("3", "1"));

        withCaching(cached -> {
            assertNull(cached.getOverview(42L, 20).lifetime());
            assertNotNull(cached.getOverview(42L, 20).lifetime());
        });
    }

    @Test
    void overviewWithoutMatchesIsNotCached() {
        when(matchDataService.getAllModesPlayerMatches(42L, 100)).thenReturn(List.of()).thenReturn(List.of(match(1L, 7L)));

        withCaching(cached -> {
            assertEquals(0, cached.getOverview(42L, 20).windowMatches());
            assertEquals(1, cached.getOverview(42L, 20).windowMatches());
        });
    }

    private void assertNoLifetime(Consumer<OpenDotaPlayerMatchDataService> failure) {
        failure.accept(matchDataService);

        var result = service.getOverview(42L, 20);

        assertNull(result.lifetime());
        assertNull(result.recentForm().winRateDelta());
        assertEquals(2, result.windowMatches());
    }

    private void withCaching(Consumer<PlayerOverviewService> test) {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.register(CacheConfig.class);
            context.registerBean(PlayerOverviewService.class, () -> service);
            context.refresh();
            test.accept(context.getBean(PlayerOverviewService.class));
        }
    }

    private OpenDotaPlayerMatchCandidate match(Long matchId, Long heroId) {
        return OpenDotaPlayerMatchCandidate.builder()
                .matchId(matchId).startTime(matchId).playerSlot(0).radiantWin(true).heroId(heroId).build();
    }
}
