package io.luck.AghsLabs.model.dtos;

import io.luck.AghsLabs.model.Enums.LearningRole;
import io.luck.AghsLabs.model.Enums.LearningType;
import io.luck.AghsLabs.model.dtos.PlayerOverviewDtos.HeroSummary;
import lombok.Builder;

import java.time.Instant;

public final class LearningDtos {
    private LearningDtos() {}

    /** {@code heroId} for a hero, {@code role} for a role, never both. */
    @Builder
    public record LearningRequest(
            LearningType type,
            Long heroId,
            LearningRole role
    ) {}

    /** {@code hero} is null for a role, {@code role} is null for a hero. */
    @Builder
    public record PlayerLearning(
            Long learningId,
            LearningType type,
            HeroSummary hero,
            LearningRole role,
            Instant createdAt
    ) {}
}
