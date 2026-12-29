package io.luck.AghsLabs.service;

import io.luck.AghsLabs.config.ProMatchEngineProperties;
import io.luck.AghsLabs.model.Enums.MatchRequestStatus;
import io.luck.AghsLabs.model.Enums.ProPlayerRole;
import io.luck.AghsLabs.model.entity.ProPlayer;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerMatchCandidate;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerMatchDetails;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaPlayerMatchDataService;
import io.luck.AghsLabs.repository.MatchRequestRepository;
import io.luck.AghsLabs.repository.ProPlayerRepository;
import io.luck.AghsLabs.service.OpenDotaPacer.BudgetSpentException;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * Collects recent ranked and tournament wins of the highest ranked professional players of each position.
 * Stored matches are skipped, so a run that stops early is continued by the next one.
 */
@Service
public class ProMatchEngine {

    private static final Logger LOGGER = Logger.getLogger(ProMatchEngine.class.getName());

    private static final int POSITIONS = 5;
    private static final int PARSE_REQUEST_UNITS = 10;
    /** Practice (used by most tournaments), tournament and ranked. */
    private static final Set<Integer> LOBBY_TYPES = Set.of(1, 2, 7);
    private static final int SAFE_LANE = 1;
    private static final int MID_LANE = 2;
    private static final int OFF_LANE = 3;

    private final DbService dbService;
    private final ProPlayerRepository proPlayerRepository;
    private final MatchRequestRepository matchRequestRepository;
    private final OpenDotaPlayerMatchDataService matchDataService;
    private final MatchService matchService;
    private final ProMatchService proMatchService;
    private final OpenDotaPacer pacer;
    private final ProMatchEngineProperties properties;

    public ProMatchEngine(DbService dbService,
                          ProPlayerRepository proPlayerRepository,
                          MatchRequestRepository matchRequestRepository,
                          OpenDotaPlayerMatchDataService matchDataService,
                          MatchService matchService,
                          ProMatchService proMatchService,
                          OpenDotaPacer pacer,
                          ProMatchEngineProperties properties) {
        this.dbService = dbService;
        this.proPlayerRepository = proPlayerRepository;
        this.matchRequestRepository = matchRequestRepository;
        this.matchDataService = matchDataService;
        this.matchService = matchService;
        this.proMatchService = proMatchService;
        this.pacer = pacer;
        this.properties = properties;
    }

    public void run() {
        LOGGER.info("Collecting pro matches");
        try {
            attempt("seed the pro players", dbService::seedProPlayers);
            if (!properties.enabled()) return;
            parse(collectMatches());
            LOGGER.info("Finished collecting pro matches");
        } catch (BudgetSpentException exception) {
            LOGGER.info("Stopped collecting pro matches early: " + exception.getMessage());
        }
    }

    /** @return matches that still have to be parsed */
    private Set<Long> collectMatches() {
        Map<Integer, Integer> playersByPosition = new HashMap<>();
        Set<Long> unparsed = new LinkedHashSet<>();

        for (ProPlayer player : proPlayerRepository.findByLeaderboardRankNotNullOrderByLeaderboardRankAscAccountIdAsc()) {
            if (allFull(playersByPosition)) break;
            attempt("collect the matches of player " + player.getAccountId(),
                    () -> collectMatches(player, playersByPosition, unparsed));
        }
        return unparsed;
    }

    private void collectMatches(ProPlayer player, Map<Integer, Integer> playersByPosition, Set<Long> unparsed) {
        List<OpenDotaPlayerMatchCandidate> wins = pacer.call(1, () -> matchDataService.getRecentWins(
                        player.getAccountId(), properties.winsChecked(), properties.maxMatchAgeDays())).stream()
                .filter(win -> win.matchId() != null && LOBBY_TYPES.contains(win.lobbyType()))
                .toList();
        Integer position = positionOf(player, wins);
        if (position == null || isFull(position, playersByPosition)) return;

        wins.stream().limit(properties.matchesPerPlayer()).forEach(win -> {
            if (proMatchService.isStored(win.matchId())) return;
            if (win.version() == null) unparsed.add(win.matchId());
            else attempt("store match " + win.matchId(), () -> store(win.matchId()));
        });
        playersByPosition.merge(position, 1, Integer::sum);
    }

    private void store(Long matchId) {
        OpenDotaPlayerMatchDetails details = pacer.call(1, () -> matchDataService.getMatchDetails(matchId));
        // Someone may have opened the match before it was parsed, which leaves the old version in the cache.
        if (details != null && !details.isParsed())
            details = pacer.call(1, () -> matchDataService.refreshMatchDetails(matchId));
        proMatchService.save(details);
    }

    private void parse(Set<Long> unparsed) {
        Set<Long> pending = new LinkedHashSet<>();
        unparsed.stream()
                // Asked for before: it is either in the queue or cannot be parsed.
                .filter(matchId -> !matchRequestRepository.existsById(matchId))
                .limit(properties.maxParseRequests())
                .forEach(matchId -> attempt("request a parse of match " + matchId, () -> {
                    pacer.call(PARSE_REQUEST_UNITS, () -> {
                        matchService.requestMatch(matchId);
                        return null;
                    });
                    pending.add(matchId);
                }));

        for (int poll = 0; poll < properties.parseMaxPolls() && !pending.isEmpty(); poll++) {
            pacer.pause(properties.parsePollInterval());
            for (Iterator<Long> matches = pending.iterator(); matches.hasNext(); ) {
                Long matchId = matches.next();
                attempt("check the parse of match " + matchId, () -> {
                    MatchRequestStatus status =
                            pacer.call(1, () -> matchService.getMatchRequestStatus(matchId).status());
                    if (status == MatchRequestStatus.PENDING) return;
                    matches.remove();
                    if (status == MatchRequestStatus.COMPLETED) store(matchId);
                    else LOGGER.info("OpenDota could not parse match " + matchId);
                });
            }
        }
    }

    /** One player or match that fails must not stop the run; a spent budget must. */
    private void attempt(String description, Runnable action) {
        try {
            action.run();
        } catch (BudgetSpentException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            LOGGER.log(Level.WARNING, "Could not " + description, exception);
        }
    }

    /**
     * OpenDota files some offlaners under core and does not split supports, so the lane decides:
     * the one the player won in most often, or the one of the newest win when tied.
     */
    static @Nullable Integer positionOf(ProPlayer player, List<OpenDotaPlayerMatchCandidate> wins) {
        ProPlayerRole role = ProPlayerRole.fromValue(player.getPlayerRole()).orElse(null);
        if (role == null) return null;
        List<Integer> positions = wins.stream()
                .map(win -> positionOf(role, win.laneRole()))
                .filter(Objects::nonNull)
                .toList();
        Map<Integer, Long> games = positions.stream()
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
        long most = games.values().stream().mapToLong(Long::longValue).max().orElse(0);
        return positions.stream().filter(position -> games.get(position) == most).findFirst().orElse(null);
    }

    private static @Nullable Integer positionOf(ProPlayerRole role, @Nullable Integer lane) {
        if (lane == null) return null;
        boolean support = role == ProPlayerRole.SUPPORT;
        return switch (lane) {
            case SAFE_LANE -> support ? 5 : 1;
            case MID_LANE -> support ? null : 2;
            case OFF_LANE -> support ? 4 : 3;
            default -> null;
        };
    }

    private boolean isFull(int position, Map<Integer, Integer> playersByPosition) {
        return playersByPosition.getOrDefault(position, 0) >= properties.playersPerPosition();
    }

    private boolean allFull(Map<Integer, Integer> playersByPosition) {
        for (int position = 1; position <= POSITIONS; position++) {
            if (!isFull(position, playersByPosition)) return false;
        }
        return true;
    }
}
