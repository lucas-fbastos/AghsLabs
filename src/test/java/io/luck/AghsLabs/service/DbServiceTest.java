package io.luck.AghsLabs.service;

import io.luck.AghsLabs.config.ProMatchEngineProperties;
import io.luck.AghsLabs.model.entity.Ability;
import io.luck.AghsLabs.model.entity.Patch;
import io.luck.AghsLabs.model.entity.ProPlayer;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaAbility;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaAbilityId;
import io.luck.AghsLabs.providers.opendota.exception.OpenDotaException;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaItem;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPatch;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayer;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaProPlayer;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaAbilityDataService;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaHeroDataService;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaItemDataService;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaPatchDataService;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaPlayerDataService;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaProPlayerDataService;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaQuota;
import io.luck.AghsLabs.repository.AbilityRepository;
import io.luck.AghsLabs.repository.HeroRepository;
import io.luck.AghsLabs.repository.ItemAbilityRepository;
import io.luck.AghsLabs.repository.ItemRepository;
import io.luck.AghsLabs.repository.PatchRepository;
import io.luck.AghsLabs.repository.ProPlayerRepository;
import io.luck.AghsLabs.repository.RoleRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DbServiceTest {

    @Test
    void seedsAbilitiesByJoiningIdsWithAbilityData() {
        var abilityRepository = mock(AbilityRepository.class);
        var abilityDataService = mock(OpenDotaAbilityDataService.class);
        when(abilityDataService.getIds()).thenReturn(List.of(
                new OpenDotaAbilityId(5003L, "antimage_mana_break")
        ));
        when(abilityDataService.getAll()).thenReturn(Map.of(
                "antimage_mana_break",
                new OpenDotaAbility(
                        "Mana Break",
                        "/apps/dota2/images/dota_react/abilities/antimage_mana_break.png"
                )
        ));
        var service = new DbService(
                mock(HeroRepository.class),
                mock(RoleRepository.class),
                mock(ProPlayerRepository.class),
                mock(OpenDotaHeroDataService.class),
                mock(OpenDotaItemDataService.class),
                mock(OpenDotaPatchDataService.class),
                mock(OpenDotaProPlayerDataService.class),
                mock(ItemSeedService.class),
                mock(PatchRepository.class),
                abilityRepository,
                abilityDataService,
                mock(ItemRepository.class), mock(ItemAbilityRepository.class),
                mock(OpenDotaPlayerDataService.class),
                mock(OpenDotaPacer.class)
        );

        service.seedAbilities();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Ability>> captor = ArgumentCaptor.forClass(List.class);
        verify(abilityRepository).saveAll(captor.capture());
        Ability ability = captor.getValue().getFirst();
        assertEquals(5003L, ability.getId());
        assertEquals("Mana Break", ability.getName());
        assertEquals("/apps/dota2/images/dota_react/abilities/antimage_mana_break.png", ability.getIcon());
    }

    @Test
    void seedsOnlyLockedProPlayersWithAMatchInTheLastThreeMonths() {
        var proPlayerRepository = mock(ProPlayerRepository.class);
        var proPlayerDataService = mock(OpenDotaProPlayerDataService.class);
        when(proPlayerDataService.getProPlayers()).thenReturn(List.of(
                proPlayer(1L, "\"" + daysAgo(80) + "\""),
                proPlayer(2L, "\"" + daysAgo(100) + "\""),
                proPlayer(3L, "\"2020-12-26T12:26:03.000Z\""),
                proPlayer(4L, "null"),
                proPlayer(5L, "\"" + daysAgo(1) + "\"", "false", "true"),
                proPlayer(6L, "\"" + daysAgo(1) + "\"", "true", "false"),
                proPlayer(7L, "\"" + daysAgo(1) + "\"", "null", "true"),
                proPlayer(8L, "\"" + daysAgo(1) + "\"", "true", "null")
        ));
        var playerDataService = mock(OpenDotaPlayerDataService.class);
        when(playerDataService.getById(1L)).thenReturn(new OpenDotaPlayer(80, 7, 9000, null, null, null));
        var service = serviceWith(proPlayerRepository, proPlayerDataService, playerDataService);

        service.seedProPlayers();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ProPlayer>> captor = ArgumentCaptor.forClass(List.class);
        verify(proPlayerRepository).saveAll(captor.capture());
        assertEquals(List.of(1L), captor.getValue().stream().map(ProPlayer::getAccountId).toList());
        ProPlayer seeded = captor.getValue().getFirst();
        assertEquals(7, seeded.getLeaderboardRank());
        assertEquals(80, seeded.getRankTier());
        assertEquals(9000, seeded.getMmrEstimate());
    }

    @Test
    void onlyMissingProPlayersAreSeededAndFailuresAreLeftOut() {
        var proPlayerRepository = mock(ProPlayerRepository.class);
        var proPlayerDataService = mock(OpenDotaProPlayerDataService.class);
        var playerDataService = mock(OpenDotaPlayerDataService.class);
        var stored = new ProPlayer();
        stored.setAccountId(1L);
        when(proPlayerRepository.findAllById(List.of(1L, 2L, 3L))).thenReturn(List.of(stored));
        when(proPlayerDataService.getProPlayers()).thenReturn(recentPlayers(1L, 2L, 3L));
        when(playerDataService.getById(2L)).thenThrow(new OpenDotaException("down", HttpStatus.BAD_GATEWAY));
        when(playerDataService.getById(3L)).thenReturn(new OpenDotaPlayer(80, null, null, null, null, null));

        serviceWith(proPlayerRepository, proPlayerDataService, playerDataService).seedProPlayers();

        verify(playerDataService, never()).getById(1L);
        assertEquals(List.of(3L), savedIds(proPlayerRepository));
    }

    @Test
    void playersReadBeforeTheBudgetEndedAreStored() {
        var proPlayerRepository = mock(ProPlayerRepository.class);
        var proPlayerDataService = mock(OpenDotaProPlayerDataService.class);
        var playerDataService = mock(OpenDotaPlayerDataService.class);
        when(proPlayerDataService.getProPlayers()).thenReturn(recentPlayers(1L, 2L));
        when(playerDataService.getById(1L)).thenReturn(new OpenDotaPlayer(80, 7, null, null, null, null));
        when(playerDataService.getById(2L)).thenThrow(new OpenDotaException("limit", HttpStatus.TOO_MANY_REQUESTS));
        var service = serviceWith(proPlayerRepository, proPlayerDataService, playerDataService);

        assertThrows(OpenDotaPacer.BudgetSpentException.class, service::seedProPlayers);

        assertEquals(List.of(1L), savedIds(proPlayerRepository));
    }

    @Test
    void startupSeedsEmptyTablesAndLeavesProPlayersToTheBackground() {
        var heroRepository = mock(HeroRepository.class);
        var heroDataService = mock(OpenDotaHeroDataService.class);
        var patchRepository = mock(PatchRepository.class);
        var patchDataService = mock(OpenDotaPatchDataService.class);
        var proPlayerDataService = mock(OpenDotaProPlayerDataService.class);
        when(patchRepository.getLatestPatch()).thenReturn(patch(61));

        new DbService(heroRepository, mock(RoleRepository.class), mock(ProPlayerRepository.class), heroDataService,
                mock(OpenDotaItemDataService.class), patchDataService, proPlayerDataService,
                mock(ItemSeedService.class), patchRepository, mock(AbilityRepository.class),
                mock(OpenDotaAbilityDataService.class), mock(ItemRepository.class), mock(ItemAbilityRepository.class),
                mock(OpenDotaPlayerDataService.class), mock(OpenDotaPacer.class)).seedTables();

        verify(heroRepository).saveAll(any());
        verifyNoInteractions(proPlayerDataService);
    }

    @Test
    void startupAddsOnlyPatchesNewerThanTheStoredOnes() {
        assertEquals(List.of(62, 63), patchesAddedAtStartup(patch(61), 60, 61, 62, 63));
        assertEquals(List.of(), patchesAddedAtStartup(patch(61), 60, 61));
        assertEquals(List.of(60, 61), patchesAddedAtStartup(null, 60, 61));
    }

    @Test
    void startupSurvivesAFailedPatchCheckOnlyWhenPatchesAreStored() {
        var patchRepository = mock(PatchRepository.class);
        var patchDataService = mock(OpenDotaPatchDataService.class);
        when(patchDataService.getAll()).thenThrow(new OpenDotaException("down", HttpStatus.BAD_GATEWAY));
        var service = serviceWith(patchRepository, patchDataService);

        assertThrows(OpenDotaException.class, service::seedTables);

        when(patchRepository.getLatestPatch()).thenReturn(patch(61));
        service.seedTables();
        verify(patchRepository, never()).saveAll(any());
    }

    @Test
    void startupAddsItemAbilitiesOnlyWhileNoneAreStored() {
        var itemAbilityRepository = mock(ItemAbilityRepository.class);
        var itemDataService = mock(OpenDotaItemDataService.class);
        var itemSeedService = mock(ItemSeedService.class);
        var blink = OpenDotaItem.builder().id(1L).build();
        when(itemDataService.getAll()).thenReturn(Map.of("blink", blink));
        var service = serviceWithStoredItems(itemAbilityRepository, itemDataService, itemSeedService);

        service.seedTables();
        when(itemAbilityRepository.count()).thenReturn(1L);
        service.seedTables();

        verify(itemSeedService).seedAbilities(argThat(items -> List.copyOf(items).equals(List.of(blink))));
        verify(itemSeedService, never()).seedItems(any());
    }

    @Test
    void startupSurvivesFailingToLoadItemAbilities() {
        var itemDataService = mock(OpenDotaItemDataService.class);
        var itemSeedService = mock(ItemSeedService.class);
        when(itemDataService.getAll()).thenThrow(new OpenDotaException("down", HttpStatus.BAD_GATEWAY));

        serviceWithStoredItems(mock(ItemAbilityRepository.class), itemDataService, itemSeedService).seedTables();

        verifyNoInteractions(itemSeedService);
    }

    private static DbService serviceWithStoredItems(ItemAbilityRepository itemAbilityRepository,
                                                    OpenDotaItemDataService itemDataService,
                                                    ItemSeedService itemSeedService) {
        var itemRepository = mock(ItemRepository.class);
        when(itemRepository.count()).thenReturn(1L);
        var patchRepository = mock(PatchRepository.class);
        when(patchRepository.getLatestPatch()).thenReturn(patch(61));
        return new DbService(mock(HeroRepository.class), mock(RoleRepository.class), mock(ProPlayerRepository.class),
                mock(OpenDotaHeroDataService.class), itemDataService, mock(OpenDotaPatchDataService.class),
                mock(OpenDotaProPlayerDataService.class), itemSeedService, patchRepository,
                mock(AbilityRepository.class), mock(OpenDotaAbilityDataService.class), itemRepository,
                itemAbilityRepository, mock(OpenDotaPlayerDataService.class), mock(OpenDotaPacer.class));
    }

    private static List<Integer> patchesAddedAtStartup(Patch latest, Integer... available) {
        var patchRepository = mock(PatchRepository.class);
        var patchDataService = mock(OpenDotaPatchDataService.class);
        when(patchRepository.getLatestPatch()).thenReturn(latest);
        when(patchDataService.getAll()).thenReturn(Arrays.stream(available)
                .map(id -> OpenDotaPatch.builder().id(id).name("7." + id).build()).toList());
        List<Integer> added = new ArrayList<>();
        when(patchRepository.saveAll(any())).thenAnswer(call -> {
            Iterable<Patch> saved = call.getArgument(0);
            saved.forEach(patch -> added.add(patch.getId()));
            return List.of();
        });
        serviceWith(patchRepository, patchDataService).seedTables();
        return added;
    }

    private static Patch patch(int id) {
        return Patch.builder().id(id).name("7." + id).build();
    }

    private static DbService serviceWith(PatchRepository patchRepository, OpenDotaPatchDataService patchDataService) {
        return new DbService(mock(HeroRepository.class), mock(RoleRepository.class), mock(ProPlayerRepository.class),
                mock(OpenDotaHeroDataService.class), mock(OpenDotaItemDataService.class), patchDataService,
                mock(OpenDotaProPlayerDataService.class), mock(ItemSeedService.class), patchRepository,
                mock(AbilityRepository.class), mock(OpenDotaAbilityDataService.class), mock(ItemRepository.class), mock(ItemAbilityRepository.class),
                mock(OpenDotaPlayerDataService.class), mock(OpenDotaPacer.class));
    }

    private static DbService serviceWith(ProPlayerRepository proPlayerRepository,
                                         OpenDotaProPlayerDataService proPlayerDataService,
                                         OpenDotaPlayerDataService playerDataService) {
        var pacer = new OpenDotaPacer(mock(OpenDotaQuota.class),
                ProMatchEngineProperties.builder().unitsPerMinute(30).build(), duration -> {});
        return new DbService(mock(HeroRepository.class), mock(RoleRepository.class), proPlayerRepository,
                mock(OpenDotaHeroDataService.class), mock(OpenDotaItemDataService.class),
                mock(OpenDotaPatchDataService.class), proPlayerDataService, mock(ItemSeedService.class),
                mock(PatchRepository.class), mock(AbilityRepository.class), mock(OpenDotaAbilityDataService.class),
                mock(ItemRepository.class), mock(ItemAbilityRepository.class), playerDataService, pacer);
    }

    private static List<Long> savedIds(ProPlayerRepository repository) {
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ProPlayer>> captor = ArgumentCaptor.forClass(List.class);
        verify(repository).saveAll(captor.capture());
        return captor.getValue().stream().map(ProPlayer::getAccountId).toList();
    }

    private static List<OpenDotaProPlayer> recentPlayers(Long... accountIds) {
        return Arrays.stream(accountIds).map(id -> proPlayer(id, "\"" + daysAgo(1) + "\"")).toList();
    }

    private static Instant daysAgo(int days) {
        return Instant.now().minus(days, ChronoUnit.DAYS);
    }

    private static OpenDotaProPlayer proPlayer(long accountId, String lastMatchTimeJson) {
        return proPlayer(accountId, lastMatchTimeJson, "true", "true");
    }

    private static OpenDotaProPlayer proPlayer(long accountId, String lastMatchTimeJson,
                                               String isProJson, String isLockedJson) {
        return JsonMapper.builder().build().readValue(
                "{\"account_id\":" + accountId + ",\"last_match_time\":" + lastMatchTimeJson
                        + ",\"is_pro\":" + isProJson + ",\"is_locked\":" + isLockedJson + "}",
                OpenDotaProPlayer.class);
    }
}
