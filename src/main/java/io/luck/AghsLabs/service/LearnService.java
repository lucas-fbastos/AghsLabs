package io.luck.AghsLabs.service;

import io.luck.AghsLabs.exception.ExternalApiException;
import io.luck.AghsLabs.model.dtos.LearnProMatch;
import io.luck.AghsLabs.model.dtos.PlayerOverviewDtos.OverviewPlayer;
import io.luck.AghsLabs.model.entity.ProMatchPlayer;
import io.luck.AghsLabs.model.entity.ProPlayer;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaMatchPlayer;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerMatchCandidate;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerMatchDetails;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaPlayerMatchDataService;
import io.luck.AghsLabs.repository.ProMatchPlayerRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Recent wins of professional players, for someone learning a position or a hero. */
@Service
public class LearnService {

    private static final Logger LOGGER = Logger.getLogger(LearnService.class.getName());
    private static final PageRequest NEWEST = PageRequest.of(0, 6);

    private final ProMatchPlayerRepository proMatchPlayerRepository;
    private final OpenDotaPlayerMatchDataService matchDataService;
    private final PlayerStatsCalculator statsCalculator;

    public LearnService(ProMatchPlayerRepository proMatchPlayerRepository,
                        OpenDotaPlayerMatchDataService matchDataService,
                        PlayerStatsCalculator statsCalculator) {
        this.proMatchPlayerRepository = proMatchPlayerRepository;
        this.matchDataService = matchDataService;
        this.statsCalculator = statsCalculator;
    }

    public List<LearnProMatch> getProMatchesByPosition(int position) {
        return toProMatches(proMatchPlayerRepository.findNewestByPosition(position, NEWEST));
    }

    public List<LearnProMatch> getProMatchesByHero(long heroId) {
        return toProMatches(proMatchPlayerRepository.findNewestByHero(heroId, NEWEST));
    }

    /** Only IDs are stored, so the numbers come from OpenDota, for all matches at once. */
    private List<LearnProMatch> toProMatches(List<ProMatchPlayer> entries) {
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var matches = entries.stream()
                    .map(entry -> CompletableFuture.supplyAsync(() -> toProMatch(entry), executor))
                    .toList();
            return matches.stream().map(CompletableFuture::join).flatMap(Optional::stream).toList();
        }
    }

    private Optional<LearnProMatch> toProMatch(ProMatchPlayer entry) {
        Long matchId = entry.getId().getMatchId();
        OpenDotaPlayerMatchDetails details;
        try {
            details = matchDataService.getMatchDetails(matchId);
        } catch (ExternalApiException | RestClientException exception) {
            LOGGER.log(Level.WARNING, "Leaving out match " + matchId + ", which could not be loaded", exception);
            return Optional.empty();
        }
        if (details == null || details.players() == null) return Optional.empty();
        return details.players().stream()
                .filter(player -> entry.getId().getProPlayerId().equals(player.accountId()))
                .findFirst()
                .map(player -> LearnProMatch.builder()
                        .position(entry.getPosition())
                        .player(toOverviewPlayer(entry.getProPlayer()))
                        .match(statsCalculator.toPlayerMatch(toCandidate(details, player),
                                Map.of(entry.getHeroId(), entry.getHero()), null))
                        .build());
    }

    private static OpenDotaPlayerMatchCandidate toCandidate(OpenDotaPlayerMatchDetails match,
                                                            OpenDotaMatchPlayer player) {
        return OpenDotaPlayerMatchCandidate.builder()
                .matchId(match.matchId())
                .playerSlot(player.playerSlot())
                .radiantWin(match.radiantWin())
                .duration(match.duration() == null ? null : match.duration().intValue())
                .gameMode(match.gameMode())
                .startTime(match.startTime())
                .heroId(player.heroId())
                .kills(player.kills())
                .deaths(player.deaths())
                .assists(player.assists())
                .lastHits(player.lastHits())
                .goldPerMinute(player.goldPerMin())
                .xpPerMinute(player.xpPerMin())
                .build();
    }

    private static OverviewPlayer toOverviewPlayer(ProPlayer pro) {
        return OverviewPlayer.builder()
                .accountId(pro.getAccountId())
                .personaName(pro.getPersonaName())
                .name(pro.getName())
                .avatarFull(pro.getAvatarImageFull())
                .profileUrl(pro.getProfileURL())
                .countryCode(pro.getLocCountryCode())
                .rankTier(pro.getRankTier())
                .leaderboardRank(pro.getLeaderboardRank())
                .pro(true)
                .teamName(pro.getTeamName())
                .teamTag(pro.getTeamTag())
                .build();
    }
}
