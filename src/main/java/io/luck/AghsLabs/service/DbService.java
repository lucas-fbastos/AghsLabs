package io.luck.AghsLabs.service;

import io.luck.AghsLabs.model.entity.*;
import io.luck.AghsLabs.repository.*;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaHero;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPatch;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaProPlayer;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaAbility;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaAbilityDataService;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaHeroDataService;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaItemDataService;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaPatchDataService;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaProPlayerDataService;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;


@Service
public class DbService {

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
            OpenDotaAbilityDataService openDotaAbilityDataService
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
    }

    public void instantiateTestDatabase() {
        seedHeroRoles();
        saveHeroesFromApi();
        seedProPlayers();
        seedItems();
        seedPatch();
        seedAbilities();
    }

    private void seedHeroRoles() {
        var roles = Arrays.stream(ROLES)
                .map(description -> Role.builder().description(description).build())
                .collect(Collectors.toSet());
        roleRepository.saveAll(roles);
    }



    /** Seeds only locked pro players with a match in the last {@value #PRO_PLAYER_ACTIVE_MONTHS} months. */
    public void seedProPlayers() {
        Instant activeSince = OffsetDateTime.now(ZoneOffset.UTC).minusMonths(PRO_PLAYER_ACTIVE_MONTHS).toInstant();
        List<ProPlayer> proPlayersToPersist = openDotaProPlayerDataService.getProPlayers()
                .stream()
                .filter(player -> Boolean.TRUE.equals(player.isPro()) && Boolean.TRUE.equals(player.isLocked()))
                .filter(player -> hasPlayedSince(player, activeSince))
                .map(this::toProPlayerEntity)
                .toList();
        this.proPlayerRepository.saveAll(proPlayersToPersist);
    }

    private boolean hasPlayedSince(OpenDotaProPlayer player, Instant activeSince) {
        return player.lastMatchTime() != null && !Instant.parse(player.lastMatchTime()).isBefore(activeSince);
    }

    private ProPlayer toProPlayerEntity(OpenDotaProPlayer player) {
        return ProPlayer.builder()
                .accountId(player.accountId())
                .mmrEstimate(player.computedMmr())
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

    private void seedPatch() {
        List<Patch> patchesToPersist = openDotaPatchDataService.getAll().stream()
                .map(this::toPatchEntity)
                .toList();
        this.patchRepository.saveAll(patchesToPersist);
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
