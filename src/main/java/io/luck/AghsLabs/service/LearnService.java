package io.luck.AghsLabs.service;

import io.luck.AghsLabs.exception.ExternalApiException;
import io.luck.AghsLabs.model.Match;
import io.luck.AghsLabs.model.dtos.LearnPlayerMatches;
import io.luck.AghsLabs.model.dtos.LearnProMatch;
import io.luck.AghsLabs.model.dtos.PlayerOverviewDtos.PlayerMatch;
import io.luck.AghsLabs.model.entity.Hero;
import io.luck.AghsLabs.model.entity.Patch;
import io.luck.AghsLabs.model.entity.ProMatchPlayer;
import io.luck.AghsLabs.model.mapper.PlayerMapper;
import io.luck.AghsLabs.model.mapper.PlayerMatchMapper;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaMatchPlayer;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerMatchCandidate;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerMatchDetails;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaPlayerMatchDataService;
import io.luck.AghsLabs.repository.PatchRepository;
import io.luck.AghsLabs.repository.ProMatchPlayerRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/** Recent wins of professional players, for someone learning a position or a hero, and their own matches to compare. */
@Service
public class LearnService {

    private static final Logger LOGGER = Logger.getLogger(LearnService.class.getName());
    static final int SAMPLE_SIZE = 6;
    private static final PageRequest NEWEST = PageRequest.of(0, SAMPLE_SIZE);
    private static final int PLAYER_MATCHES = 20;
    /** More than are returned, because some are left out afterwards. */
    private static final int PLAYER_MATCHES_CHECKED = 50;

    private final ProMatchPlayerRepository proMatchPlayerRepository;
    private final OpenDotaPlayerMatchDataService matchDataService;
    private final PatchRepository patchRepository;
    private final HeroService heroService;
    private final MatchPairingService pairingService;

    public LearnService(ProMatchPlayerRepository proMatchPlayerRepository,
                        OpenDotaPlayerMatchDataService matchDataService,
                        PatchRepository patchRepository,
                        HeroService heroService,
                        MatchPairingService pairingService) {
        this.proMatchPlayerRepository = proMatchPlayerRepository;
        this.matchDataService = matchDataService;
        this.patchRepository = patchRepository;
        this.heroService = heroService;
        this.pairingService = pairingService;
    }

    public List<LearnProMatch> getProMatchesByPosition(int position) {
        return toProMatches(proMatchPlayerRepository.findNewestByPosition(position, NEWEST));
    }

    public List<LearnProMatch> getProMatchesByHero(long heroId) {
        return toProMatches(proMatchPlayerRepository.findNewestByHero(heroId, NEWEST));
    }

    /** Matches of the latest patch, or of the one before it when there are none. */
    public LearnPlayerMatches getPlayerMatches(long accountId, long heroId) {
        List<Patch> patches = patchRepository.findTop2ByOrderByIdDesc();
        if (patches.isEmpty()) {
            LOGGER.warning("No patch is stored, so the matches of player " + accountId + " cannot be loaded");
            return LearnPlayerMatches.builder().matches(List.of()).build();
        }
        Patch latest = patches.getFirst();
        for (Patch patch : patches) {
            List<PlayerMatch> matches = playerMatches(accountId, heroId, patch);
            if (!matches.isEmpty()) {
                return LearnPlayerMatches.builder()
                        .patch(patch.getName())
                        .olderPatch(patch != latest)
                        .matches(matches)
                        .build();
            }
            LOGGER.info("Player " + accountId + " has no matches with hero " + heroId + " on patch " + patch.getName());
        }
        return LearnPlayerMatches.builder().patch(latest.getName()).matches(List.of()).build();
    }

    private List<PlayerMatch> playerMatches(long accountId, long heroId, Patch patch) {
        List<OpenDotaPlayerMatchCandidate> found = matchDataService.getPlayerHeroMatches(
                accountId, heroId, patch.getId(), PLAYER_MATCHES_CHECKED);
        if (found == null) return List.of();
        List<OpenDotaPlayerMatchCandidate> usable = found.stream()
                .filter(Match.LEARNER_MATCH)
                .filter(pairingService::isEligible)
                .limit(PLAYER_MATCHES)
                .toList();
        if (usable.isEmpty()) return List.of();
        Map<Long, Hero> heroesById = heroService.getAllById(Set.of(heroId)).stream()
                .collect(Collectors.toMap(Hero::getId, Function.identity()));
        return usable.stream().map(match -> PlayerMatchMapper.toPlayerMatch(match, heroesById, null)).toList();
    }

    /** Only IDs are stored, so the numbers come from OpenDota, for all matches at once. */
    List<LearnProMatch> toProMatches(List<ProMatchPlayer> entries) {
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
                        .player(PlayerMapper.toOverviewPlayer(entry.getProPlayer()))
                        .match(PlayerMatchMapper.toPlayerMatch(toCandidate(details, player),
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
}
