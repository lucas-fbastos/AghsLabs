package io.luck.AghsLabs.model.dtos;

import io.luck.AghsLabs.model.Enums.MatchRequestStatus;
import lombok.Builder;

@Builder
public record MatchRequestStatusResponse(
        Long matchId,
        MatchRequestStatus status
) {}
