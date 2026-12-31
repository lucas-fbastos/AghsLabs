package io.luck.AghsLabs.service;

import io.luck.AghsLabs.exception.BadRequestException;
import io.luck.AghsLabs.exception.ExternalApiException;
import io.luck.AghsLabs.exception.ResourceNotFoundException;
import io.luck.AghsLabs.model.Enums.MatchRequestStatus;
import io.luck.AghsLabs.model.entity.MatchRequest;
import io.luck.AghsLabs.providers.opendota.exception.OpenDotaException;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaMatchRequest;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaMatchRequestDataService;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaPlayerMatchDataService;
import io.luck.AghsLabs.repository.MatchRequestRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Follows the parse jobs of matches, once per match however many people wait for it. Asking for a status never
 * calls OpenDota; {@link #checkNext()} does, for one job at a time.
 */
@Service
public class MatchParseService {

    private static final Logger LOGGER = Logger.getLogger(MatchParseService.class.getName());
    /** The least time between two checks of the same job. */
    static final Duration CHECK_INTERVAL = Duration.ofSeconds(10);
    /** How long a job is followed after someone last asked for it, and how long a failed one is not tried again. */
    static final Duration RETENTION = Duration.ofMinutes(5);

    private final OpenDotaMatchRequestDataService requestDataService;
    private final OpenDotaPlayerMatchDataService matchDataService;
    private final MatchRequestRepository matchRequestRepository;
    private final Clock clock;
    private final Map<Long, Job> jobs = new ConcurrentHashMap<>();

    @Autowired
    public MatchParseService(OpenDotaMatchRequestDataService requestDataService,
                             OpenDotaPlayerMatchDataService matchDataService,
                             MatchRequestRepository matchRequestRepository) {
        this(requestDataService, matchDataService, matchRequestRepository, Clock.systemUTC());
    }

    MatchParseService(OpenDotaMatchRequestDataService requestDataService,
                      OpenDotaPlayerMatchDataService matchDataService,
                      MatchRequestRepository matchRequestRepository,
                      Clock clock) {
        this.requestDataService = requestDataService;
        this.matchDataService = matchDataService;
        this.matchRequestRepository = matchRequestRepository;
        this.clock = clock;
    }

    /** Asks OpenDota to fully parse the match, unless a job for it is pending, done or failed only recently. */
    public void request(Long matchId) {
        Job job = track(matchId);
        // Requests for the same match wait here, so only the first one can submit a job.
        synchronized (job) {
            if (job.status != null) return;
            Optional<MatchRequest> stored = matchRequestRepository.findById(matchId);
            // Not followed any more, for example since a restart. Checking the job is cheaper than a new one.
            if (stored.isPresent()) {
                MatchRequestStatus status = fetchStatus(matchId, stored.get().getJobId());
                if (status != MatchRequestStatus.FAILED) {
                    job.start(stored.get().getJobId(), status, clock.instant());
                    return;
                }
            }
            Long jobId = submit(matchId);
            MatchRequest matchRequest = stored.orElseGet(() -> MatchRequest.builder().matchId(matchId).build());
            matchRequest.setJobId(jobId);
            matchRequestRepository.save(matchRequest);
            job.start(jobId, MatchRequestStatus.PENDING, clock.instant());
        }
    }

    /** The last known status. A stored job that is not followed any more is pending until its next check. */
    public MatchRequestStatus getStatus(Long matchId) {
        Job job = track(matchId);
        MatchRequestStatus status = job.status;
        if (status != null) return status;
        synchronized (job) {
            if (job.status == null) {
                MatchRequest stored = matchRequestRepository.findById(matchId).orElseThrow(
                        () -> new ResourceNotFoundException("No parse was requested for match " + matchId));
                job.start(stored.getJobId(), MatchRequestStatus.PENDING, Instant.EPOCH);
            }
            return job.status;
        }
    }

    /** Checks the pending job that waited longest, so the number of calls does not grow with the number of jobs. */
    public void checkNext() {
        Instant now = clock.instant();
        jobs.keySet().forEach(matchId ->
                jobs.computeIfPresent(matchId, (_, job) -> job.isOver(now.minus(RETENTION)) ? null : job));
        jobs.entrySet().stream()
                .filter(entry -> entry.getValue().status == MatchRequestStatus.PENDING)
                .filter(entry -> !entry.getValue().changedAt.isAfter(now.minus(CHECK_INTERVAL)))
                .min(Comparator.comparing(entry -> entry.getValue().changedAt))
                .ifPresent(entry -> check(entry.getKey(), entry.getValue()));
    }

    private void check(Long matchId, Job job) {
        MatchRequestStatus status = MatchRequestStatus.PENDING;
        try {
            status = fetchStatus(matchId, job.jobId);
        } catch (ExternalApiException | RestClientException exception) {
            LOGGER.log(Level.WARNING, "Could not check the parse of match " + matchId + ", trying again later", exception);
        }
        job.update(status, clock.instant());
    }

    /** Counts as asking for the match, so its job is followed for longer. */
    private Job track(Long matchId) {
        return jobs.compute(matchId, (_, existing) -> {
            Job job = existing == null ? new Job() : existing;
            job.askedAt = clock.instant();
            return job;
        });
    }

    private MatchRequestStatus fetchStatus(Long matchId, Long jobId) {
        if (requestDataService.getRequestStatus(jobId) != null) return MatchRequestStatus.PENDING;

        // OpenDota drops finished jobs without saying how they ended, so the match itself has to tell.
        var details = matchDataService.refreshMatchDetails(matchId);
        return details != null && details.isParsed() ? MatchRequestStatus.COMPLETED : MatchRequestStatus.FAILED;
    }

    private Long submit(Long matchId) {
        OpenDotaMatchRequest response;
        try {
            response = requestDataService.requestMatch(matchId);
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

    /** Written under its lock until it has a status, and only by {@link #checkNext()} from then on. */
    private static final class Job {
        private volatile Instant askedAt;
        private volatile Long jobId;
        /** When the job was submitted or last checked. */
        private volatile Instant changedAt;
        /** Null until the job is known. Set last, because the other fields are read once it is there. */
        private volatile MatchRequestStatus status;

        private void start(Long jobId, MatchRequestStatus status, Instant changedAt) {
            this.jobId = jobId;
            update(status, changedAt);
        }

        private void update(MatchRequestStatus status, Instant changedAt) {
            this.changedAt = changedAt;
            this.status = status;
        }

        private boolean isOver(Instant limit) {
            return askedAt.isBefore(limit) || status == MatchRequestStatus.FAILED && changedAt.isBefore(limit);
        }
    }
}
