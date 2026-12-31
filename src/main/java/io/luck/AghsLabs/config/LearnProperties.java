package io.luck.AghsLabs.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** OpenDota calls that looking for more pro wins leaves for the rest of the app. See application.yaml. */
@ConfigurationProperties("learn")
public record LearnProperties(int reservedPerMinute, int reservedPerDay) {}
