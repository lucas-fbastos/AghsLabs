package io.luck.AghsLabs.providers.opendota.service;

import io.luck.AghsLabs.config.CacheConfig;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerMatchCandidate;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerMatch;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerMatchDetails;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerRatio;
import org.jspecify.annotations.NonNull;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Optional;

@Service
public class OpenDotaPlayerMatchDataService {

    private static final String[] COMPARISON_PROJECT = {
            "match_id", "account_id", "player_slot", "radiant_win", "duration",
            "game_mode", "lobby_type", "hero_id", "start_time", "version", "patch",
            "kills", "deaths", "assists", "leaver_status", "last_hits", "denies",
            "gold_per_min", "xp_per_min", "hero_damage", "tower_damage",
            "hero_healing", "lane", "lane_role", "item_0", "item_1", "item_2",
            "item_3", "item_4", "item_5"
    };
    private static final String[] FEATURED_WIN_PROJECT = {
            "match_id", "player_slot", "radiant_win", "duration", "game_mode",
            "hero_id", "start_time", "kills", "deaths", "assists"
    };
    private static final String[] OVERVIEW_PROJECT = {
            "match_id", "player_slot", "radiant_win", "duration", "game_mode",
            "hero_id", "start_time", "kills", "deaths", "assists",
            "last_hits", "gold_per_min", "xp_per_min"
    };

    private static final String[] RECENT_WINS_PROJECT = {
            "match_id", "version", "lobby_type", "lane_role", "hero_id", "start_time"
    };
    private static final String[] HERO_MATCHES_PROJECT = {
            "match_id", "player_slot", "radiant_win", "duration", "game_mode", "lobby_type",
            "hero_id", "start_time", "leaver_status", "kills", "deaths", "assists",
            "last_hits", "gold_per_min", "xp_per_min"
    };

    private final RestClient restClient;

    public OpenDotaPlayerMatchDataService(RestClient restClient) {
        this.restClient = restClient;
    }

    public List<OpenDotaPlayerMatch> getPlayerRecentMatches(Long playerId){
        return restClient.get()
                .uri("players/{playerId}/recentMatches",playerId)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {
                });
    }

    @Cacheable(cacheNames = CacheConfig.PLAYER_MATCH_CANDIDATES,
            key = "#playerId + ':' + #limit", unless = "#result == null || #result.isEmpty()")
    public List<OpenDotaPlayerMatchCandidate> getPlayerMatches(@NonNull Long playerId, int limit) {
        return restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("players/{playerId}/matches")
                        .queryParam("limit", limit)
                        .queryParam("project", (Object[]) COMPARISON_PROJECT)
                        .build(playerId))
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
    }

    /** Unlike {@link #getPlayerMatches}, includes modes that OpenDota leaves out by default, such as Turbo. */
    @Cacheable(cacheNames = CacheConfig.PLAYER_MATCH_CANDIDATES,
            key = "'all:' + #playerId + ':' + #limit", unless = "#result == null || #result.isEmpty()")
    public List<OpenDotaPlayerMatchCandidate> getAllModesPlayerMatches(@NonNull Long playerId, int limit) {
        return restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("players/{playerId}/matches")
                        .queryParam("limit", limit)
                        .queryParam("significant", 0)
                        .queryParam("project", (Object[]) OVERVIEW_PROJECT)
                        .build(playerId))
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
    }

    /** Newest first, and only of one patch. Leaves out Turbo, like {@link #getPlayerMatches}. */
    @Cacheable(cacheNames = CacheConfig.PLAYER_MATCH_CANDIDATES,
            key = "'hero:' + #playerId + ':' + #heroId + ':' + #patchId + ':' + #limit",
            unless = "#result == null || #result.isEmpty()")
    public List<OpenDotaPlayerMatchCandidate> getPlayerHeroMatches(@NonNull Long playerId, long heroId,
                                                                   int patchId, int limit) {
        return restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("players/{playerId}/matches")
                        .queryParam("hero_id", heroId)
                        .queryParam("patch", patchId)
                        .queryParam("limit", limit)
                        .queryParam("project", (Object[]) HERO_MATCHES_PROJECT)
                        .build(playerId))
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
    }

    public OpenDotaPlayerMatchCandidate getLatestWonMatch(@NonNull Long playerId) {
        List<OpenDotaPlayerMatchCandidate> matches = restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("players/{playerId}/matches")
                        .queryParam("win", 1)
                        .queryParam("limit", 1)
                        .queryParam("project", (Object[]) FEATURED_WIN_PROJECT)
                        .build(playerId))
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
        return matches == null || matches.isEmpty() ? null : matches.getFirst();
    }

    /** Newest first. {@code version} is set only on matches that OpenDota has parsed. */
    public List<OpenDotaPlayerMatchCandidate> getRecentWins(@NonNull Long playerId, int limit, int days) {
        List<OpenDotaPlayerMatchCandidate> wins = restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("players/{playerId}/matches")
                        .queryParam("win", 1)
                        .queryParam("limit", limit)
                        .queryParam("date", days)
                        .queryParam("project", (Object[]) RECENT_WINS_PROJECT)
                        .build(playerId))
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
        return wins == null ? List.of() : wins;
    }

    /** Newest first, like {@link #getRecentWins} but of any age. A hero of 0 stands for any. */
    @Cacheable(cacheNames = CacheConfig.PLAYER_MATCH_CANDIDATES,
            key = "'wins:' + #playerId + ':' + #heroId + ':' + #limit",
            unless = "#result == null || #result.isEmpty()")
    public List<OpenDotaPlayerMatchCandidate> getWins(long playerId, long heroId, int limit) {
        return restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("players/{playerId}/matches")
                        .queryParam("win", 1)
                        .queryParamIfPresent("hero_id", heroId == 0 ? Optional.empty() : Optional.of(heroId))
                        .queryParam("limit", limit)
                        .queryParam("project", (Object[]) RECENT_WINS_PROJECT)
                        .build(playerId))
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
    }

    public OpenDotaPlayerRatio getPlayerRatio(@NonNull Long playerId){
        return restClient.get()
                .uri("players/{playerId}/wl",playerId)
                .retrieve()
                .body(OpenDotaPlayerRatio.class);
    }

    /** Unlike {@link #getPlayerRatio}, includes modes that OpenDota leaves out by default, such as Turbo. */
    public OpenDotaPlayerRatio getAllModesPlayerRatio(@NonNull Long playerId){
        return restClient.get()
                .uri("players/{playerId}/wl?significant=0",playerId)
                .retrieve()
                .body(OpenDotaPlayerRatio.class);
    }

    @Cacheable(cacheNames = CacheConfig.MATCH_DETAILS, key = "#matchId",
            unless = "#result == null || #result.players() == null")
    public OpenDotaPlayerMatchDetails getMatchDetails(@NonNull Long matchId){
        return fetchMatchDetails(matchId);
    }

    /** Skips the cached details and replaces them, for a match that may have been parsed since. */
    @CachePut(cacheNames = CacheConfig.MATCH_DETAILS, key = "#matchId",
            unless = "#result == null || #result.players() == null")
    public OpenDotaPlayerMatchDetails refreshMatchDetails(@NonNull Long matchId){
        return fetchMatchDetails(matchId);
    }

    private OpenDotaPlayerMatchDetails fetchMatchDetails(Long matchId){
        return restClient.get()
                .uri("matches/{matchId}", matchId)
                .retrieve()
                .body(OpenDotaPlayerMatchDetails.class);
    }
}
