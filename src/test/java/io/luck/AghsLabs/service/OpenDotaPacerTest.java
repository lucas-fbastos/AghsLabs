package io.luck.AghsLabs.service;

import io.luck.AghsLabs.config.ProMatchEngineProperties;
import io.luck.AghsLabs.providers.opendota.exception.OpenDotaException;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaQuota;
import io.luck.AghsLabs.service.OpenDotaPacer.BudgetSpentException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@SuppressWarnings("unchecked")
class OpenDotaPacerTest {

    private final List<Duration> pauses = new ArrayList<>();
    private final OpenDotaQuota quota = mock(OpenDotaQuota.class);
    private final Supplier<String> request = mock(Supplier.class);
    private final ProMatchEngineProperties properties = ProMatchEngineProperties.builder()
            .unitsPerMinute(30).reservedPerMinute(25).reservedPerDay(1000).build();
    private final OpenDotaPacer pacer = new OpenDotaPacer(quota, properties, pauses::add);

    @Test
    void expensiveCallsWaitLonger() {
        when(request.get()).thenReturn("answer");

        assertEquals("answer", pacer.call(1, request));
        pacer.call(10, request);

        assertEquals(List.of(Duration.ofSeconds(2), Duration.ofSeconds(20)), pauses);
    }

    @Test
    void waitsForTheNextMinuteWhenUsersNeedTheRestOfThisOne() {
        when(quota.minuteBelow(26)).thenReturn(true);

        pacer.call(1, request);

        assertEquals(List.of(Duration.ofSeconds(2), Duration.ofMinutes(1)), pauses);
    }

    @Test
    void stopsBeforeUsingTheCallsReservedForTheDay() {
        when(quota.dayBelow(1001)).thenReturn(true);

        assertThrows(BudgetSpentException.class, () -> pacer.call(1, request));
        verifyNoInteractions(request);
    }

    @Test
    void retriesOnceAfterTheRateLimitWasReached() {
        when(request.get()).thenThrow(rateLimited()).thenReturn("answer");

        assertEquals("answer", pacer.call(1, request));
        assertTrue(pauses.contains(Duration.ofMinutes(1)));
    }

    @Test
    void stopsWhenTheRateLimitIsReachedAgain() {
        when(request.get()).thenThrow(rateLimited());

        assertThrows(BudgetSpentException.class, () -> pacer.call(1, request));
        verify(request, times(2)).get();
    }

    @Test
    void otherFailuresAreNotRetried() {
        var failure = new OpenDotaException("down", HttpStatus.SERVICE_UNAVAILABLE);
        when(request.get()).thenThrow(failure);

        assertSame(failure, assertThrows(OpenDotaException.class, () -> pacer.call(1, request)));
        verify(request).get();
    }

    @Test
    void interruptionStopsTheRunAndIsKept() {
        var interrupted = new OpenDotaPacer(quota, properties, duration -> {
            throw new InterruptedException();
        });

        assertThrows(BudgetSpentException.class, () -> interrupted.call(1, request));
        assertTrue(Thread.interrupted());
        verifyNoInteractions(request);
    }

    private static OpenDotaException rateLimited() {
        return new OpenDotaException("limit", HttpStatus.TOO_MANY_REQUESTS);
    }
}
