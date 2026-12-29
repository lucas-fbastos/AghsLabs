package io.luck.AghsLabs.providers.opendota.service;

import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

/** What OpenDota last said is left of our rate limits, counting every call of the application. */
@Component
public class OpenDotaQuota {

    static final String REMAINING_MINUTE = "X-Rate-Limit-Remaining-Minute";
    static final String REMAINING_DAY = "X-Rate-Limit-Remaining-Day";

    private final Clock clock;
    private volatile @Nullable Reading minute;
    private volatile @Nullable Reading day;

    public OpenDotaQuota() {
        this(Clock.systemUTC());
    }

    OpenDotaQuota(Clock clock) {
        this.clock = clock;
    }

    public void record(HttpHeaders headers) {
        minute = read(headers, REMAINING_MINUTE, minute);
        day = read(headers, REMAINING_DAY, day);
    }

    /** False when unknown, for example with an API key or after the limit was reset. */
    public boolean minuteBelow(int calls) {
        Reading reading = minute;
        return reading != null && reading.remaining() < calls
                && reading.at().isAfter(clock.instant().minus(Duration.ofMinutes(1)));
    }

    /** False when unknown, for example with an API key or after the limit was reset. */
    public boolean dayBelow(int calls) {
        Reading reading = day;
        return reading != null && reading.remaining() < calls
                && utcDate(reading.at()).equals(utcDate(clock.instant()));
    }

    private @Nullable Reading read(HttpHeaders headers, String name, @Nullable Reading previous) {
        String value = headers.getFirst(name);
        if (value == null) return previous;
        try {
            return new Reading(Integer.parseInt(value.trim()), clock.instant());
        } catch (NumberFormatException exception) {
            return previous;
        }
    }

    private static LocalDate utcDate(Instant instant) {
        return LocalDate.ofInstant(instant, ZoneOffset.UTC);
    }

    private record Reading(int remaining, Instant at) {}
}
