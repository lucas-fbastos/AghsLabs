package io.luck.AghsLabs.config;

import lombok.Builder;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/** Limits of the background task that collects wins of professional players. See application.yaml. */
@Builder(toBuilder = true)
@ConfigurationProperties("pro-match-engine")
public record ProMatchEngineProperties(
        boolean enabled,
        Duration initialDelay,
        Duration interval,
        int playersPerPosition,
        int matchesPerPlayer,
        int winsChecked,
        int maxMatchAgeDays,
        int maxParseRequests,
        Duration parsePollInterval,
        int parseMaxPolls,
        int unitsPerMinute,
        int reservedPerMinute,
        int reservedPerDay
) {}
