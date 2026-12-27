package io.luck.AghsLabs.providers.opendota.model;

import lombok.Builder;

/** Response of OpenDota's POST /request/{matchId} endpoint. */
@Builder
public record OpenDotaMatchRequest(Job job) {

    @Builder
    public record Job(Long jobId) {}
}
