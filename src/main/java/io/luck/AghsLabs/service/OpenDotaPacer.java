package io.luck.AghsLabs.service;

import io.luck.AghsLabs.config.ProMatchEngineProperties;
import io.luck.AghsLabs.providers.opendota.exception.OpenDotaException;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaQuota;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.function.Supplier;

/** Spreads the OpenDota calls of a background task out, so the users of the app keep most of the rate limit. */
@Component
public class OpenDotaPacer {

    private static final Duration LIMIT_WINDOW = Duration.ofMinutes(1);

    private final OpenDotaQuota quota;
    private final ProMatchEngineProperties properties;
    private final Sleeper sleeper;

    @Autowired
    public OpenDotaPacer(OpenDotaQuota quota, ProMatchEngineProperties properties) {
        this(quota, properties, Thread::sleep);
    }

    OpenDotaPacer(OpenDotaQuota quota, ProMatchEngineProperties properties, Sleeper sleeper) {
        this.quota = quota;
        this.properties = properties;
        this.sleeper = sleeper;
    }

    /**
     * Waits for its turn, then makes the call.
     *
     * @param units what OpenDota counts the call as
     * @throws BudgetSpentException when the caller should stop until its next run
     */
    public <T> T call(int units, Supplier<T> request) {
        waitForTurn(units);
        try {
            return request.get();
        } catch (OpenDotaException exception) {
            if (notRateLimited(exception)) throw exception;
        }
        pause(LIMIT_WINDOW);
        waitForTurn(units);
        try {
            return request.get();
        } catch (OpenDotaException exception) {
            if (notRateLimited(exception)) throw exception;
            throw new BudgetSpentException("OpenDota keeps answering that the rate limit was reached");
        }
    }

    public void pause(Duration duration) {
        try {
            sleeper.sleep(duration);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new BudgetSpentException("The application is shutting down");
        }
    }

    private void waitForTurn(int units) {
        if (quota.dayBelow(properties.reservedPerDay() + units))
            throw new BudgetSpentException("The rest of today's OpenDota calls is reserved for users");
        pause(LIMIT_WINDOW.multipliedBy(units).dividedBy(properties.unitsPerMinute()));
        if (quota.minuteBelow(properties.reservedPerMinute() + units)) pause(LIMIT_WINDOW);
    }

    private static boolean notRateLimited(OpenDotaException exception) {
        return !HttpStatus.TOO_MANY_REQUESTS.equals(exception.getStatusCode());
    }

    @FunctionalInterface
    interface Sleeper {
        void sleep(Duration duration) throws InterruptedException;
    }

    /** Ends the current run. Everything stored so far is kept. */
    public static class BudgetSpentException extends RuntimeException {
        BudgetSpentException(String message) {
            super(message);
        }
    }
}
