package io.luck.AghsLabs.service;

import io.luck.AghsLabs.exception.BadRequestException;
import io.luck.AghsLabs.exception.ResourceNotFoundException;
import io.luck.AghsLabs.model.Enums.MatchRequestStatus;
import io.luck.AghsLabs.model.entity.MatchRequest;
import io.luck.AghsLabs.providers.opendota.exception.OpenDotaException;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaMatchRequest;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaMatchRequestStatus;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerMatchDetails;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaMatchRequestDataService;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaPlayerMatchDataService;
import io.luck.AghsLabs.repository.MatchRequestRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class MatchParseServiceTest {

    private final OpenDotaPlayerMatchDataService matches = mock(OpenDotaPlayerMatchDataService.class);
    private final OpenDotaMatchRequestDataService requests = mock(OpenDotaMatchRequestDataService.class);
    private final MatchRequestRepository repository = mock(MatchRequestRepository.class);
    private final Clock clock = mock(Clock.class);
    private final MatchParseService service = new MatchParseService(requests, matches, repository, clock);
    private Instant now = Instant.parse("2026-12-31T12:00:00Z");

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenAnswer(_ -> now);
        // Match 1 gets job 101, and so on.
        when(requests.requestMatch(anyLong())).thenAnswer(call ->
                new OpenDotaMatchRequest(new OpenDotaMatchRequest.Job(100 + call.<Long>getArgument(0))));
    }

    @Test
    void firstRequestStoresTheJob() {
        service.request(1L);

        var saved = ArgumentCaptor.forClass(MatchRequest.class);
        verify(repository).save(saved.capture());
        assertEquals(1L, saved.getValue().getMatchId());
        assertEquals(101L, saved.getValue().getJobId());
        assertEquals(MatchRequestStatus.PENDING, service.getStatus(1L));
    }

    @Test
    void pendingJobIsReused() {
        service.request(1L);
        service.request(1L);

        verify(requests, times(1)).requestMatch(1L);
    }

    @Test
    void simultaneousRequestsSubmitOneJob() {
        when(requests.requestMatch(1L)).thenAnswer(_ -> {
            Thread.sleep(50);
            return new OpenDotaMatchRequest(new OpenDotaMatchRequest.Job(101L));
        });

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            IntStream.range(0, 20)
                    .mapToObj(_ -> CompletableFuture.runAsync(() -> service.request(1L), executor))
                    .toList()
                    .forEach(CompletableFuture::join);
        }

        verify(requests, times(1)).requestMatch(1L);
    }

    @Test
    void storedJobStillInTheQueueIsReusedAfterARestart() {
        stored();
        queued(7L);

        service.request(1L);

        verify(requests, never()).requestMatch(1L);
        assertEquals(MatchRequestStatus.PENDING, service.getStatus(1L));
    }

    @Test
    void storedJobThatParsedTheMatchIsNotRepeated() {
        stored();
        parsed(22);

        service.request(1L);

        verify(requests, never()).requestMatch(1L);
        assertEquals(MatchRequestStatus.COMPLETED, service.getStatus(1L));
    }

    @Test
    void storedJobThatFailedIsReplaced() {
        var stored = stored();
        parsed(null);

        service.request(1L);

        assertEquals(101L, stored.getJobId());
        verify(repository).save(stored);
        assertEquals(MatchRequestStatus.PENDING, service.getStatus(1L));
    }

    @Test
    void failedParseIsOnlyRepeatedAfterAWhile() {
        service.request(1L);
        checkAfter(MatchParseService.CHECK_INTERVAL);
        assertEquals(MatchRequestStatus.FAILED, service.getStatus(1L));

        service.request(1L);
        verify(requests, times(1)).requestMatch(1L);

        // Asking all the time does not put it off.
        now = now.plus(MatchParseService.RETENTION);
        service.getStatus(1L);
        checkAfter(Duration.ofSeconds(1));
        service.request(1L);
        verify(requests, times(2)).requestMatch(1L);
    }

    @Test
    void matchRejectedByOpenDotaIsABadRequest() {
        when(requests.requestMatch(1L)).thenThrow(new OpenDotaException("rejected", HttpStatus.BAD_REQUEST));

        assertThrows(BadRequestException.class, () -> service.request(1L));
        verify(repository, never()).save(any());
    }

    @Test
    void otherOpenDotaFailuresAreKeptAndCanBeTriedAgain() {
        var failure = new OpenDotaException("down", HttpStatus.SERVICE_UNAVAILABLE);
        when(requests.requestMatch(1L)).thenThrow(failure)
                .thenReturn(new OpenDotaMatchRequest(new OpenDotaMatchRequest.Job(101L)));

        assertSame(failure, assertThrows(OpenDotaException.class, () -> service.request(1L)));
        service.request(1L);

        assertEquals(MatchRequestStatus.PENDING, service.getStatus(1L));
    }

    @Test
    void responseWithoutJobIsAProviderFailure() {
        when(requests.requestMatch(1L)).thenReturn(new OpenDotaMatchRequest(null));

        assertThrows(OpenDotaException.class, () -> service.request(1L));
        verify(repository, never()).save(any());
    }

    @Test
    void askingForTheStatusNeverCallsOpenDota() {
        stored();

        for (int user = 0; user < 100; user++) assertEquals(MatchRequestStatus.PENDING, service.getStatus(1L));

        verifyNoInteractions(requests, matches);
    }

    @Test
    void statusOfAMatchThatWasNotRequestedIsNotFound() {
        assertThrows(ResourceNotFoundException.class, () -> service.getStatus(1L));
        service.checkNext();
        verifyNoInteractions(requests, matches);
    }

    @Test
    void finishedJobWithParsedMatchIsCompletedAndNotCheckedAgain() {
        service.request(1L);
        parsed(22);

        checkAfter(MatchParseService.CHECK_INTERVAL);
        checkAfter(MatchParseService.CHECK_INTERVAL);

        assertEquals(MatchRequestStatus.COMPLETED, service.getStatus(1L));
        verify(requests, times(1)).getRequestStatus(101L);
    }

    @Test
    void sameJobIsNotCheckedTooOften() {
        queued(101L);
        service.request(1L);

        checkAfter(Duration.ofSeconds(9));
        verify(requests, never()).getRequestStatus(101L);
        checkAfter(Duration.ofSeconds(1));
        checkAfter(Duration.ofSeconds(9));
        verify(requests, times(1)).getRequestStatus(101L);
    }

    @Test
    void jobsTakeTurns() {
        queued(101L);
        queued(102L);
        service.request(1L);
        service.request(2L);

        checkAfter(MatchParseService.CHECK_INTERVAL);
        checkAfter(Duration.ofSeconds(1));

        verify(requests, times(1)).getRequestStatus(101L);
        verify(requests, times(1)).getRequestStatus(102L);
    }

    @Test
    void failedCheckIsRepeatedLater() {
        service.request(1L);
        parsed(22);
        when(requests.getRequestStatus(101L))
                .thenThrow(new OpenDotaException("down", HttpStatus.SERVICE_UNAVAILABLE)).thenReturn(null);

        checkAfter(MatchParseService.CHECK_INTERVAL);
        assertEquals(MatchRequestStatus.PENDING, service.getStatus(1L));
        checkAfter(MatchParseService.CHECK_INTERVAL);
        assertEquals(MatchRequestStatus.COMPLETED, service.getStatus(1L));
    }

    @Test
    void jobNobodyAsksForIsNotChecked() {
        service.request(1L);

        checkAfter(MatchParseService.RETENTION.plusSeconds(1));

        verify(requests, never()).getRequestStatus(anyLong());
    }

    private void checkAfter(Duration duration) {
        now = now.plus(duration);
        service.checkNext();
    }

    private MatchRequest stored() {
        var request = new MatchRequest(1L, 7L);
        when(repository.findById(1L)).thenReturn(Optional.of(request));
        return request;
    }

    private void queued(Long jobId) {
        when(requests.getRequestStatus(jobId)).thenReturn(OpenDotaMatchRequestStatus.builder().jobId(jobId).build());
    }

    private void parsed(Integer version) {
        when(matches.refreshMatchDetails(1L))
                .thenReturn(OpenDotaPlayerMatchDetails.builder().matchId(1L).version(version).build());
    }
}
