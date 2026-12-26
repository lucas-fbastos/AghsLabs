package io.luck.AghsLabs.service;

import io.luck.AghsLabs.config.CacheConfig;
import io.luck.AghsLabs.exception.ExternalApiException;
import io.luck.AghsLabs.exception.ResourceNotFoundException;
import io.luck.AghsLabs.model.dtos.PlayerOverviewDtos.Lifetime;
import io.luck.AghsLabs.model.dtos.PlayerOverviewDtos.OverviewPlayer;
import io.luck.AghsLabs.model.dtos.PlayerOverviewDtos.PlayerOverview;
import io.luck.AghsLabs.model.entity.Hero;
import io.luck.AghsLabs.model.entity.Player;
import io.luck.AghsLabs.model.entity.ProPlayer;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerMatchCandidate;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerRatio;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaPlayerMatchDataService;
import io.luck.AghsLabs.repository.ProPlayerRepository;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClientException;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

@Service
public class PlayerOverviewService {

    private static final Logger LOGGER = Logger.getLogger(PlayerOverviewService.class.getName());

    private final PlayerService playerService;
    private final HeroService heroService;
    private final ProPlayerRepository proPlayerRepository;
    private final OpenDotaPlayerMatchDataService matchDataService;
    private final PlayerStatsCalculator statsCalculator;

    public PlayerOverviewService(PlayerService playerService,
                                 HeroService heroService,
                                 ProPlayerRepository proPlayerRepository,
                                 OpenDotaPlayerMatchDataService matchDataService,
                                 PlayerStatsCalculator statsCalculator) {
        this.playerService = playerService;
        this.heroService = heroService;
        this.proPlayerRepository = proPlayerRepository;
        this.matchDataService = matchDataService;
        this.statsCalculator = statsCalculator;
    }

    @Cacheable(cacheNames = CacheConfig.PLAYER_OVERVIEWS, key = "#playerId + ':' + #matchLimit",
            unless = "#result.windowMatches() == 0 || #result.lifetime() == null")
    public PlayerOverview getOverview(Long playerId, int matchLimit) {
        Player player = playerService.getPlayerById(playerId);
        List<OpenDotaPlayerMatchCandidate> rows =
                matchDataService.getAllModesPlayerMatches(playerId, PlayerStatsCalculator.WINDOW_SIZE);
        if (rows == null) rows = List.of();

        // OpenDota answers unknown accounts with an empty profile instead of a 404.
        if (rows.isEmpty() && !StringUtils.hasText(player.getPersonaName())
                && !StringUtils.hasText(player.getAvatarImageFull())) {
            throw new ResourceNotFoundException("Player " + playerId + " was not found");
        }

        ProPlayer pro = proPlayerRepository.findById(playerId).orElse(null);
        return statsCalculator.calculate(toOverviewPlayer(playerId, player, pro), fetchLifetime(playerId),
                rows, heroesById(rows), matchLimit);
    }

    /** The page still works without lifetime numbers, so a failure here is not passed on. */
    private Lifetime fetchLifetime(Long playerId) {
        try {
            OpenDotaPlayerRatio ratio = matchDataService.getAllModesPlayerRatio(playerId);
            return ratio == null ? null
                    : statsCalculator.lifetime(Long.parseLong(ratio.win()), Long.parseLong(ratio.lose()));
        } catch (ExternalApiException | RestClientException | NumberFormatException exception) {
            LOGGER.log(Level.WARNING, "Lifetime wins and losses are unavailable for player " + playerId, exception);
            return null;
        }
    }

    private Map<Long, Hero> heroesById(List<OpenDotaPlayerMatchCandidate> rows) {
        Set<Long> heroIds = rows.stream()
                .filter(Objects::nonNull)
                .map(OpenDotaPlayerMatchCandidate::heroId)
                .filter(PlayerStatsCalculator::hasHero)
                .collect(Collectors.toSet());
        return heroService.getAllById(heroIds).stream()
                .collect(Collectors.toMap(Hero::getId, Function.identity()));
    }

    private OverviewPlayer toOverviewPlayer(Long playerId, Player player, ProPlayer pro) {
        return OverviewPlayer.builder()
                .accountId(playerId)
                .personaName(player.getPersonaName())
                .name(player.getName())
                .avatarFull(player.getAvatarImageFull())
                .profileUrl(player.getProfileURL())
                .countryCode(player.getLocCountryCode())
                .rankTier(player.getRankTier())
                .leaderboardRank(player.getLeaderboardRank())
                .pro(pro != null)
                .teamName(pro == null ? null : pro.getTeamName())
                .teamTag(pro == null ? null : pro.getTeamTag())
                .build();
    }
}
