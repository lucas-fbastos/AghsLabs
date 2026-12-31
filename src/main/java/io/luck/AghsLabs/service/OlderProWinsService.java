package io.luck.AghsLabs.service;

import io.luck.AghsLabs.config.LearnProperties;
import io.luck.AghsLabs.exception.ExternalApiException;
import io.luck.AghsLabs.exception.QuotaReservedException;
import io.luck.AghsLabs.model.LearnCursor;
import io.luck.AghsLabs.model.Match;
import io.luck.AghsLabs.model.ProWinFilter;
import io.luck.AghsLabs.model.entity.ProMatch;
import io.luck.AghsLabs.model.entity.ProMatchPlayer;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerMatchCandidate;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerMatchDetails;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaPlayerMatchDataService;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaQuota;
import io.luck.AghsLabs.repository.ProMatchPlayerRepository;
import io.luck.AghsLabs.repository.ProMatchRepository;
import io.luck.AghsLabs.service.ProWinSearchService.Wins;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/** Finds wins of one professional player that are not stored yet, and stores them. */
@Service
public class OlderProWinsService {

    private static final Logger LOGGER = Logger.getLogger(OlderProWinsService.class.getName());
    private static final int WINS_CHECKED = 100;
    private static final int BATCH_SIZE = ProWinSearchService.PAGE_SIZE;
    /** The position is only known once a match is loaded, so a whole batch can turn out not to match. */
    private static final int MAX_BATCHES = 2;

    private final OpenDotaPlayerMatchDataService matchDataService;
    private final ProMatchService proMatchService;
    private final ProMatchRepository proMatchRepository;
    private final ProMatchPlayerRepository proMatchPlayerRepository;
    private final OpenDotaQuota quota;
    private final LearnProperties properties;

    public OlderProWinsService(OpenDotaPlayerMatchDataService matchDataService,
                               ProMatchService proMatchService,
                               ProMatchRepository proMatchRepository,
                               ProMatchPlayerRepository proMatchPlayerRepository,
                               OpenDotaQuota quota,
                               LearnProperties properties) {
        this.matchDataService = matchDataService;
        this.proMatchService = proMatchService;
        this.proMatchRepository = proMatchRepository;
        this.proMatchPlayerRepository = proMatchPlayerRepository;
        this.quota = quota;
        this.properties = properties;
    }

    Wins find(ProWinFilter filter, LearnCursor.OnOpenDota from) {
        if (quota.dayBelow(properties.reservedPerDay()) || quota.minuteBelow(properties.reservedPerMinute()))
            throw new QuotaReservedException("Too many match requests right now. Please try again later");

        List<Long> candidates = findCandidates(filter, from);
        int checked = 0;
        List<ProMatchPlayer> entries = List.of();
        for (int batch = 0; batch < MAX_BATCHES && entries.isEmpty() && checked < candidates.size(); batch++) {
            List<Long> matchIds = candidates.subList(checked, Math.min(checked + BATCH_SIZE, candidates.size()));
            store(matchIds);
            entries = proMatchPlayerRepository.findByMatches(
                    matchIds, filter.position(), filter.heroId(), filter.proPlayerId());
            checked += matchIds.size();
        }
        boolean finished = checked == candidates.size();
        return new Wins(entries, finished ? null : new LearnCursor.OnOpenDota(candidates.get(checked - 1)));
    }

    /** Parsed ranked and tournament wins after the cursor that are not stored, newest first. */
    private List<Long> findCandidates(ProWinFilter filter, LearnCursor.OnOpenDota from) {
        List<OpenDotaPlayerMatchCandidate> wins =
                matchDataService.getWins(filter.proPlayerId(), filter.heroId(), WINS_CHECKED);
        if (wins == null) return List.of();
        List<Long> matchIds = wins.stream()
                .filter(win -> win.matchId() != null && win.matchId() < from.matchId())
                .filter(win -> win.version() != null && Match.PRO_MATCH.test(win))
                .filter(win -> filter.position() == ProWinFilter.ANY
                        || Objects.equals(win.laneRole(), laneOf(filter.position())))
                .map(OpenDotaPlayerMatchCandidate::matchId)
                .sorted(Comparator.reverseOrder())
                .toList();
        Set<Long> stored = proMatchRepository.findAllById(matchIds).stream()
                .map(ProMatch::getMatchId)
                .collect(Collectors.toSet());
        return matchIds.stream().filter(matchId -> !stored.contains(matchId)).toList();
    }

    /** OpenDota numbers lanes 1 (safe), 2 (mid) and 3 (off); supports share one with a core. */
    private static Integer laneOf(int position) {
        return switch (position) {
            case 1, 5 -> 1;
            case 2 -> 2;
            default -> 3;
        };
    }

    /**
     * Each match is saved on its own thread, so not in the persistence context of the web request. Entries saved
     * there would be found again without their hero and player.
     */
    private void store(List<Long> matchIds) {
        List<RuntimeException> failures;
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var results = matchIds.stream()
                    .map(matchId -> CompletableFuture.supplyAsync(() -> store(matchId), executor))
                    .toList();
            failures = results.stream().map(CompletableFuture::join).filter(Objects::nonNull).toList();
        }
        // Otherwise an outage would look like a player without more wins.
        if (failures.size() == matchIds.size()) throw failures.getFirst();
    }

    /** @return why the match could not be loaded, or null when it was */
    private @Nullable RuntimeException store(Long matchId) {
        try {
            OpenDotaPlayerMatchDetails details = matchDataService.getMatchDetails(matchId);
            // Someone may have opened the match before it was parsed, which leaves the old version in the cache.
            if (details != null && !details.isParsed()) details = matchDataService.refreshMatchDetails(matchId);
            proMatchService.save(details);
        } catch (ExternalApiException | RestClientException exception) {
            LOGGER.log(Level.WARNING, "Leaving out match " + matchId + ", which could not be loaded", exception);
            return exception;
        } catch (DataIntegrityViolationException exception) {
            LOGGER.info("Match " + matchId + " was stored by another request");
        }
        return null;
    }
}
