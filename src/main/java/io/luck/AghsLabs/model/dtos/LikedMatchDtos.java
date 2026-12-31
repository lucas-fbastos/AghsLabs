package io.luck.AghsLabs.model.dtos;

import java.time.Instant;

public final class LikedMatchDtos {
    private LikedMatchDtos() {}

    public record LikeRequest(Long matchId) {}

    public record SavedMatch(Long matchId, Instant createdAt) {}
}
