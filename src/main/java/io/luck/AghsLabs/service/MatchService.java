package io.luck.AghsLabs.service;

import io.luck.AghsLabs.exception.BadRequestException;
import io.luck.AghsLabs.exception.ExternalApiException;
import io.luck.AghsLabs.exception.ResourceNotFoundException;
import io.luck.AghsLabs.model.*;
import io.luck.AghsLabs.model.Enums.MatchRequestStatus;
import io.luck.AghsLabs.model.dtos.MatchOverview;
import io.luck.AghsLabs.model.dtos.MatchRequestStatusResponse;
import io.luck.AghsLabs.model.entity.MatchRequest;
import io.luck.AghsLabs.providers.opendota.exception.OpenDotaException;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaMatchRequest;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaMatchRequestDataService;
import io.luck.AghsLabs.repository.MatchRequestRepository;
import io.luck.AghsLabs.model.mapper.LiveMatchMapper;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaLiveMatch;
import io.luck.AghsLabs.repository.HeroRepository;
import io.luck.AghsLabs.model.entity.Hero;
import io.luck.AghsLabs.model.entity.Item;
import io.luck.AghsLabs.model.mapper.MatchDetailsMapper;
import io.luck.AghsLabs.model.mapper.MatchOverviewMapper;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaMatchPlayer;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerMatch;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerMatchDetails;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerRatio;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaLiveDataService;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaPlayerMatchDataService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

@Service
public class MatchService {

    private static final Logger LOGGER = Logger.getLogger(MatchService.class.getName());

    private final HeroService heroService;
    private final HeroRepository heroRepository;
    private final ItemService itemService;
    private final MatchInsightsCalculator matchInsightsCalculator;
    private final OpenDotaPlayerMatchDataService openDotaPlayerMatchDataService;
    private final OpenDotaLiveDataService openDotaLiveDataService;
    private final OpenDotaMatchRequestDataService openDotaMatchRequestDataService;
    private final MatchRequestRepository matchRequestRepository;

    public MatchService(HeroService heroService,
                        HeroRepository heroRepository,
                        ItemService itemService,
                        MatchInsightsCalculator matchInsightsCalculator,
                        OpenDotaPlayerMatchDataService openDotaPlayerMatchDataService,
                        OpenDotaLiveDataService openDotaLiveDataService,
                        OpenDotaMatchRequestDataService openDotaMatchRequestDataService,
                        MatchRequestRepository matchRequestRepository) {
        this.heroService = heroService;
        this.heroRepository = heroRepository;
        this.itemService = itemService;
        this.matchInsightsCalculator = matchInsightsCalculator;
        this.openDotaLiveDataService = openDotaLiveDataService;
        this.openDotaPlayerMatchDataService = openDotaPlayerMatchDataService;
        this.openDotaMatchRequestDataService = openDotaMatchRequestDataService;
        this.matchRequestRepository = matchRequestRepository;
    }

    public List<MatchSummary> getRecentMatches(Long playerId) {

        var recentMatches = openDotaPlayerMatchDataService.getPlayerRecentMatches(playerId);

        if (recentMatches == null || recentMatches.isEmpty())
            return Collections.emptyList();

        var heroesIds = recentMatches.stream()
                .map(OpenDotaPlayerMatch::heroId)
                .collect(Collectors.toSet());

        List<Hero> heroes = heroService.getAllById(heroesIds);
        Map<Long, Hero> heroMap = heroes.stream()
                .collect(Collectors.toMap(
                        Hero::getId,
                        Function.identity()
                ));

        return recentMatches.stream()
                .map(match -> MatchSummary.from(
                        match,
                        heroMap.get(match.heroId())
                ))
                .toList();
    }

    public OpenDotaPlayerRatio getWinLose(Long playerId) {
        var openDotaPlayerRatio = openDotaPlayerMatchDataService.getPlayerRatio(playerId);
        if(openDotaPlayerRatio == null)
            return OpenDotaPlayerRatio.DEFAULT;
        return openDotaPlayerRatio;
    }

    public Match getMatchDetails(Long matchId) {
        return toMatch(openDotaPlayerMatchDataService.getMatchDetails(matchId));
    }

    /** In the given order. Leaves out matches that could not be loaded, such as live ones. */
    public List<MatchOverview> getMatchOverviews(List<Long> matchIds) {
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var overviews = matchIds.stream()
                    .distinct()
                    .map(matchId -> CompletableFuture.supplyAsync(() -> getMatchOverview(matchId), executor))
                    .toList();
            return overviews.stream().map(CompletableFuture::join).flatMap(Optional::stream).toList();
        }
    }

    private Optional<MatchOverview> getMatchOverview(Long matchId) {
        OpenDotaPlayerMatchDetails details;
        try {
            details = openDotaPlayerMatchDataService.getMatchDetails(matchId);
        } catch (ExternalApiException | RestClientException exception) {
            LOGGER.log(Level.WARNING, "Leaving out match " + matchId + ", which could not be loaded", exception);
            return Optional.empty();
        }
        if (details == null || details.players() == null || details.players().isEmpty()) return Optional.empty();
        return Optional.of(MatchOverviewMapper.convert(toMatch(details)));
    }

    private Match toMatch(OpenDotaPlayerMatchDetails openDotaMatchDetails) {
        var players = openDotaMatchDetails.players();

        var heroIds = players.stream()
                .map(OpenDotaMatchPlayer::heroId)
                .collect(Collectors.toSet());
        Map<Long, Hero> heroesById = heroService.getAllById(heroIds).stream()
                .collect(Collectors.toMap(Hero::getId, Function.identity()));

        var itemIds = players.stream()
                .flatMap(player -> player.getItems().stream())
                .filter(id -> id != null && id > 0)
                .collect(Collectors.toSet());

        Map<Long, Item> itemsById = itemService.getAllById(itemIds).stream()
                .collect(Collectors.toMap(Item::getItemId, Function.identity()));

        Match match = MatchDetailsMapper.convert(openDotaMatchDetails, heroesById, itemsById);
        match.setInsights(matchInsightsCalculator.calculate(match));
        return match;
    }

    public MatchChat getMatchChat(Long matchId) {
        var details = openDotaPlayerMatchDataService.getMatchDetails(matchId);
        return details == null ? null : MatchDetailsMapper.convertChat(details);
    }

    public MatchWards getMatchWards(Long matchId) {
        var details = openDotaPlayerMatchDataService.getMatchDetails(matchId);
        return details == null ? null : MatchDetailsMapper.convertWards(details);
    }

    /** Asks OpenDota to fully parse the match and stores the job, replacing the one of an earlier request. */
    public void requestMatch(Long matchId) {
        Long jobId = submitMatchRequest(matchId);
        MatchRequest matchRequest = matchRequestRepository.findById(matchId)
                .orElseGet(() -> MatchRequest.builder().matchId(matchId).build());
        matchRequest.setJobId(jobId);
        matchRequestRepository.save(matchRequest);
    }

    private Long submitMatchRequest(Long matchId) {
        OpenDotaMatchRequest response;
        try {
            response = openDotaMatchRequestDataService.requestMatch(matchId);
        } catch (OpenDotaException exception) {
            // OpenDota answers 400 for unknown matches and for event matches.
            if (HttpStatus.BAD_REQUEST.equals(exception.getStatusCode()))
                throw new BadRequestException("Match " + matchId + " cannot be parsed");
            throw exception;
        }
        if (response == null || response.job() == null || response.job().jobId() == null)
            throw new OpenDotaException("OpenDota returned no job for match " + matchId, (Throwable) null);
        return response.job().jobId();
    }

    public MatchRequestStatusResponse getMatchRequestStatus(Long matchId) {
        MatchRequest matchRequest = matchRequestRepository.findById(matchId)
                .orElseThrow(() -> new ResourceNotFoundException("No parse was requested for match " + matchId));
        return new MatchRequestStatusResponse(matchId, resolveStatus(matchRequest));
    }

    private MatchRequestStatus resolveStatus(MatchRequest matchRequest) {
        if (openDotaMatchRequestDataService.getRequestStatus(matchRequest.getJobId()) != null)
            return MatchRequestStatus.PENDING;

        // OpenDota drops finished jobs without saying how they ended, so the match itself has to tell.
        var details = openDotaPlayerMatchDataService.refreshMatchDetails(matchRequest.getMatchId());
        return details != null && details.isParsed() ? MatchRequestStatus.COMPLETED : MatchRequestStatus.FAILED;
    }

    public Set<LiveMatch> getLiveMatches(Integer limit) {
        var matches = openDotaLiveDataService.getLiveMatches();
        if (matches == null || matches.isEmpty()) return Collections.emptySet();

        var limitedMatches = limit == null ? matches : matches.stream().limit(limit).toList();
        var heroIds = limitedMatches.stream()
                .filter(match -> match.players() != null)
                .flatMap(match -> match.players().stream())
                .map(OpenDotaLiveMatch.OpenDotaLivePlayer::heroId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        var matchHeroes = new HashSet<>(heroRepository.findAllById(heroIds));
        return LiveMatchMapper.convert(limitedMatches, matchHeroes);
    }
}
