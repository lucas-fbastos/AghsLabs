package io.luck.AghsLabs.providers.opendota.model;

import lombok.Builder;

import java.time.Instant;

/** Subset of the fields returned by OpenDota's GET /request/{jobId} endpoint. */
@Builder
public record OpenDotaMatchRequestStatus(
        Long jobId,
        String type,
        Instant timestamp,
        Integer attempts
) {}
