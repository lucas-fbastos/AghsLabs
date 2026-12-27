package io.luck.AghsLabs.service;

import io.luck.AghsLabs.exception.BadRequestException;
import io.luck.AghsLabs.exception.ResourceNotFoundException;
import io.luck.AghsLabs.mapper.MatchDetailsMapper;
import io.luck.AghsLabs.model.Enums.MatchRequestStatus;
import io.luck.AghsLabs.model.entity.MatchRequest;
import io.luck.AghsLabs.providers.opendota.exception.OpenDotaException;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaMatchRequest;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaMatchRequestStatus;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerMatchDetails;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaLiveDataService;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaMatchRequestDataService;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaPlayerMatchDataService;
import io.luck.AghsLabs.repository.HeroRepository;
import io.luck.AghsLabs.repository.MatchRequestRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class MatchServiceRequestTest {

    private final OpenDotaPlayerMatchDataService matches = mock(OpenDotaPlayerMatchDataService.class);
    private final OpenDotaMatchRequestDataService requests = mock(OpenDotaMatchRequestDataService.class);
    private final MatchRequestRepository repository = mock(MatchRequestRepository.class);
    private final MatchService service = new MatchService(mock(HeroService.class), mock(HeroRepository.class),
            mock(ItemService.class), mock(MatchDetailsMapper.class), mock(MatchInsightsCalculator.class),
            matches, mock(OpenDotaLiveDataService.class), requests, repository);

    @Test
    void firstRequestStoresTheJob() {
        when(requests.requestMatch(1L)).thenReturn(new OpenDotaMatchRequest(new OpenDotaMatchRequest.Job(7L)));

        service.requestMatch(1L);

        var saved = ArgumentCaptor.forClass(MatchRequest.class);
        verify(repository).save(saved.capture());
        assertEquals(1L, saved.getValue().getMatchId());
        assertEquals(7L, saved.getValue().getJobId());
    }

    @Test
    void repeatedRequestUpdatesTheStoredJob() {
        var stored = stored();
        when(requests.requestMatch(1L)).thenReturn(new OpenDotaMatchRequest(new OpenDotaMatchRequest.Job(8L)));

        service.requestMatch(1L);

        assertEquals(8L, stored.getJobId());
        verify(repository).save(stored);
    }

    @Test
    void matchRejectedByOpenDotaIsABadRequest() {
        when(requests.requestMatch(1L)).thenThrow(new OpenDotaException("rejected", HttpStatus.BAD_REQUEST));

        assertThrows(BadRequestException.class, () -> service.requestMatch(1L));
        verifyNoInteractions(repository);
    }

    @Test
    void otherOpenDotaFailuresAreKept() {
        var failure = new OpenDotaException("down", HttpStatus.SERVICE_UNAVAILABLE);
        when(requests.requestMatch(1L)).thenThrow(failure);

        assertSame(failure, assertThrows(OpenDotaException.class, () -> service.requestMatch(1L)));
    }

    @Test
    void responseWithoutJobIsAProviderFailure() {
        when(requests.requestMatch(1L)).thenReturn(new OpenDotaMatchRequest(null));

        assertThrows(OpenDotaException.class, () -> service.requestMatch(1L));
        verifyNoInteractions(repository);
    }

    @Test
    void queuedJobIsPending() {
        stored();
        when(requests.getRequestStatus(7L)).thenReturn(OpenDotaMatchRequestStatus.builder().jobId(7L).build());

        assertEquals(MatchRequestStatus.PENDING, service.getMatchRequestStatus(1L).status());
        verifyNoInteractions(matches);
    }

    @Test
    void finishedJobWithParsedMatchIsCompleted() {
        stored();
        when(matches.refreshMatchDetails(1L))
                .thenReturn(OpenDotaPlayerMatchDetails.builder().matchId(1L).version(22).build());

        assertEquals(MatchRequestStatus.COMPLETED, service.getMatchRequestStatus(1L).status());
    }

    @Test
    void finishedJobWithUnparsedMatchIsFailed() {
        stored();
        when(matches.refreshMatchDetails(1L))
                .thenReturn(OpenDotaPlayerMatchDetails.builder().matchId(1L).build());

        assertEquals(MatchRequestStatus.FAILED, service.getMatchRequestStatus(1L).status());
    }

    @Test
    void statusOfAMatchThatWasNotRequestedIsNotFound() {
        assertThrows(ResourceNotFoundException.class, () -> service.getMatchRequestStatus(1L));
        verifyNoInteractions(requests, matches);
    }

    private MatchRequest stored() {
        var request = new MatchRequest(1L, 7L);
        when(repository.findById(1L)).thenReturn(Optional.of(request));
        return request;
    }
}
