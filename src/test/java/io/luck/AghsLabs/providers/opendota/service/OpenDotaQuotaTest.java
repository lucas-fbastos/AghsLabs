package io.luck.AghsLabs.providers.opendota.service;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OpenDotaQuotaTest {

    private Instant now = Instant.parse("2026-12-28T23:30:00Z");
    private final OpenDotaQuota quota = new OpenDotaQuota(new Clock() {
        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    });

    @Test
    void nothingIsBelowWhileUnknown() {
        quota.record(new HttpHeaders());

        assertFalse(quota.minuteBelow(100));
        assertFalse(quota.dayBelow(100));
    }

    @Test
    void readingsAreForgottenOnceTheLimitResets() {
        record("20", "900");
        assertTrue(quota.minuteBelow(21));
        assertFalse(quota.minuteBelow(20));
        assertTrue(quota.dayBelow(901));

        now = now.plus(Duration.ofMinutes(2));
        assertFalse(quota.minuteBelow(21));
        assertTrue(quota.dayBelow(901));

        now = now.plus(Duration.ofHours(1));
        assertFalse(quota.dayBelow(901));
    }

    @Test
    void unreadableOrMissingHeadersKeepTheLastReading() {
        record("20", "900");
        record("many", "");
        quota.record(new HttpHeaders());

        assertTrue(quota.minuteBelow(21));
        assertTrue(quota.dayBelow(901));
    }

    private void record(String minute, String day) {
        var headers = new HttpHeaders();
        headers.set("x-rate-limit-remaining-minute", minute);
        headers.set("x-rate-limit-remaining-day", day);
        quota.record(headers);
    }
}
