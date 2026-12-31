package io.luck.AghsLabs.service;

import io.luck.AghsLabs.exception.ExternalApiException;
import io.luck.AghsLabs.model.entity.*;
import io.luck.AghsLabs.repository.*;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaHero;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPatch;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayer;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaProPlayer;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaAbility;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaAbilityDataService;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaHeroDataService;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaItemDataService;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaPatchDataService;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaPlayerDataService;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaProPlayerDataService;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;


@Service
public class DbService {

    private static final Logger LOGGER = Logger.getLogger(DbService.class.getName());

    private final HeroRepository heroRepository;
    private final RoleRepository roleRepository;
    private final ProPlayerRepository proPlayerRepository;
    private final OpenDotaHeroDataService openDotaHeroDataService;
    private final OpenDotaItemDataService openDotaItemDataService;
    private final OpenDotaPatchDataService openDotaPatchDataService;
    private final OpenDotaProPlayerDataService openDotaProPlayerDataService;
    private final ItemSeedService itemSeedService;
    private final PatchRepository patchRepository;
    private final AbilityRepository abilityRepository;
    private final ItemRepository itemRepository;
    private final ItemAbilityRepository itemAbilityRepository;
    private final OpenDotaPlayerDataService openDotaPlayerDataService;
    private final OpenDotaPacer pacer;
    private final OpenDotaAbilityDataService openDotaAbilityDataService;

    private static final String[] ROLES = {"Carry", "Nuker", "Initiator", "Disabler", "Support", "Escape", "Durable", "Pusher"};
    private static final int PRO_PLAYER_ACTIVE_MONTHS = 3;

    public DbService(
            HeroRepository heroRepository,
            RoleRepository roleRepository,
            ProPlayerRepository proPlayerRepository,
            OpenDotaHeroDataService openDotaHeroDataService,
            OpenDotaItemDataService openDotaItemDataService,
            OpenDotaPatchDataService openDotaPatchDataService,
            OpenDotaProPlayerDataService openDotaProPlayerDataService,
            ItemSeedService itemSeedService,
            PatchRepository patchRepository,
            AbilityRepository abilityRepository,
            OpenDotaAbilityDataService openDotaAbilityDataService,
            ItemRepository itemRepository,
            ItemAbilityRepository itemAbilityRepository,
            OpenDotaPlayerDataService openDotaPlayerDataService,
            OpenDotaPacer pacer
    ) {
        this.heroRepository = heroRepository;
        this.roleRepository = roleRepository;
        this.proPlayerRepository = proPlayerRepository;
        this.openDotaHeroDataService = openDotaHeroDataService;
        this.openDotaItemDataService = openDotaItemDataService;
        this.openDotaPatchDataService = openDotaPatchDataService;
        this.openDotaProPlayerDataService = openDotaProPlayerDataService;
        this.itemSeedService = itemSeedService;
        this.patchRepository = patchRepository;
        this.abilityRepository = abilityRepository;
        this.openDotaAbilityDataService = openDotaAbilityDataService;
        this.itemRepository = itemRepository;
        this.itemAbilityRepository = itemAbilityRepository;
        this.openDotaPlayerDataService = openDotaPlayerDataService;
        this.pacer = pacer;
    }

    /**
     * The schema outlives restarts, so tables that already have rows are left alone, except for new patches.
     * Pro players take minutes and are seeded in the background, see {@link #seedProPlayers()}.
     */
    public void seedTables() {
        seedIfEmpty(roleRepository, this::seedHeroRoles);
        seedIfEmpty(heroRepository, this::saveHeroesFromApi);
        seedIfEmpty(itemRepository, this::seedItems);
        seedIfEmpty(itemAbilityRepository, this::seedItemAbilities);
        refreshPatches();
        seedIfEmpty(abilityRepository, this::seedAbilities);
    }

    private void seedIfEmpty(JpaRepository<?, ?> repository, Runnable seed) {
        if (repository.count() == 0) seed.run();
    }

    private void seedHeroRoles() {
        var roles = Arrays.stream(ROLES)
                .map(description -> Role.builder().description(description).build())
                .collect(Collectors.toSet());
        roleRepository.saveAll(roles);
    }



    /**
     * Adds locked pro players with a match in the last {@value #PRO_PLAYER_ACTIVE_MONTHS} months, complete with
     * their rank. Stored players are never changed. OpenDota has no list with ranks, so this makes one paced call
     * per new player; one that fails is not stored and is tried again the next time.
     */
    public void seedProPlayers() {
        Instant activeSince = OffsetDateTime.now(ZoneOffset.UTC).minusMonths(PRO_PLAYER_ACTIVE_MONTHS).toInstant();
        List<OpenDotaProPlayer> activePlayers = pacer.call(1, openDotaProPlayerDataService::getProPlayers)
                .stream()
                .filter(player -> Boolean.TRUE.equals(player.isPro()) && Boolean.TRUE.equals(player.isLocked()))
                .filter(player -> hasPlayedSince(player, activeSince))
                .toList();
        Set<Long> storedIds = proPlayerRepository
                .findAllById(activePlayers.stream().map(OpenDotaProPlayer::accountId).toList())
                .stream()
                .map(ProPlayer::getAccountId)
                .collect(Collectors.toSet());

        List<ProPlayer> proPlayersToPersist = new ArrayList<>();
        try {
            for (OpenDotaProPlayer player : activePlayers) {
                if (storedIds.contains(player.accountId())) continue;
                OpenDotaPlayer profile = fetchProfile(player.accountId());
                if (profile != null) proPlayersToPersist.add(toProPlayerEntity(player, profile));
            }
        } finally {
            // Also when the OpenDota budget ends halfway: the next run continues with the players that are missing.
            this.proPlayerRepository.saveAll(proPlayersToPersist);
        }
    }

    private OpenDotaPlayer fetchProfile(Long accountId) {
        try {
            return pacer.call(1, () -> openDotaPlayerDataService.getById(accountId));
        } catch (ExternalApiException | RestClientException exception) {
            LOGGER.log(Level.WARNING, "Leaving out pro player " + accountId + ", whose rank could not be read", exception);
            return null;
        }
    }

    private boolean hasPlayedSince(OpenDotaProPlayer player, Instant activeSince) {
        return player.lastMatchTime() != null && !Instant.parse(player.lastMatchTime()).isBefore(activeSince);
    }

    private ProPlayer toProPlayerEntity(OpenDotaProPlayer player, OpenDotaPlayer profile) {
        return ProPlayer.builder()
                .accountId(player.accountId())
                .leaderboardRank(profile.leaderboardRank())
                .rankTier(profile.rankTier())
                .mmrEstimate(profile.computedMmr())
                .personaName(player.personaName())
                .name(player.name())
                .cheese(player.cheese())
                .steamId(player.steamId())
                .avatarImage(player.avatar())
                .avatarImageMedium(player.avatarMedium())
                .avatarImageFull(player.avatarFull())
                .profileURL(player.profileUrl())
                .lastLogin(player.lastLogin())
                .locCountryCode(player.locCountryCode())
                .teamName(player.teamName())
                .teamTag(player.teamTag())
                .playerRole(player.fantasyRole())
                .teamId(player.teamId())
                .isLocked(player.isLocked())
                .lockedUntil(player.lockedUntil())
                .lastMatchTime(player.lastMatchTime())
                .build();
    }

    private void saveHeroesFromApi() {
        Map<String, Role> rolesByDescription = roleRepository.findAll()
                .stream()
                .collect(Collectors.toMap(Role::getDescription, role -> role));

        List<Hero> heroesToPersist = openDotaHeroDataService.getAll()
                .values()
                .stream()
                .map(hero -> this.toHeroEntity(hero, rolesByDescription))
                .toList();
        heroRepository.saveAll(heroesToPersist);
    }

    private Hero toHeroEntity(OpenDotaHero hero, Map<String, Role> rolesByDescription) {
        List<Role> roles = hero.roles().stream()
                .map(rolesByDescription::get)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        return Hero.builder()
                .id(hero.id())
                .name(hero.name())
                .localizedName(hero.localizedName())
                .primaryAttribute(hero.primaryAttribute())
                .attackType(hero.attackType())
                .image(hero.img())
                .icon(hero.icon())
                .roles(roles)
                .build();
    }

    private void seedItems() {
        itemSeedService.seedItems(openDotaItemDataService.getAll().values());
    }

    private void seedItemAbilities() {
        try {
            itemSeedService.seedAbilities(openDotaItemDataService.getAll().values());
        } catch (ExternalApiException | RestClientException exception) {
            // Items only lack their descriptions until the next start.
            LOGGER.log(Level.WARNING, "Could not load the item abilities", exception);
        }
    }

    /** Adds the patches released since the newest stored one. Stored patches are never changed. */
    private void refreshPatches() {
        Patch latest = patchRepository.getLatestPatch();
        List<OpenDotaPatch> patches;
        try {
            patches = openDotaPatchDataService.getAll();
        } catch (ExternalApiException | RestClientException exception) {
            // Without any patch the app cannot work; with an outdated one it can.
            if (latest == null) throw exception;
            LOGGER.log(Level.WARNING, "Could not check for new patches, so " + latest.getName()
                    + " stays the latest", exception);
            return;
        }
        List<Patch> newPatches = patches.stream()
                .filter(patch -> latest == null || patch.id() > latest.getId())
                .map(this::toPatchEntity)
                .toList();
        if (newPatches.isEmpty()) {
            LOGGER.info("No new patches");
            return;
        }
        patchRepository.saveAll(newPatches);
        LOGGER.info("Added patches " + newPatches.stream().map(Patch::getName).collect(Collectors.joining(", ")));
    }

    private Patch toPatchEntity(OpenDotaPatch patch) {
        return Patch.builder()
                .id(patch.id())
                .date(patch.date())
                .name(patch.name())
                .build();
    }

    public void seedAbilities() {
        Map<String, OpenDotaAbility> abilitiesByName = openDotaAbilityDataService.getAll();
        if (abilitiesByName == null) {
            abilitiesByName = Map.of();
        }

        Map<String, OpenDotaAbility> abilityData = abilitiesByName;
        List<Ability> abilitiesToPersist = openDotaAbilityDataService.getIds().stream()
                .map(abilityId -> {
                    OpenDotaAbility ability = abilityData.get(abilityId.name());
                    return Ability.builder()
                            .id(abilityId.id())
                            .name(ability == null ? null : ability.displayName())
                            .icon(ability == null ? null : ability.img())
                            .build();
                })
                .toList();

        abilityRepository.saveAll(abilitiesToPersist);
    }
}
