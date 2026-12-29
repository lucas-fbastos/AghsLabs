package io.luck.AghsLabs.model.dtos;

import io.luck.AghsLabs.model.dtos.PlayerOverviewDtos.OverviewPlayer;
import io.luck.AghsLabs.model.dtos.PlayerOverviewDtos.PlayerMatch;
import lombok.Builder;

/** A recent win of a professional player. {@code position} is 1 to 5, or null when it is not known. */
@Builder
public record LearnProMatch(
        Integer position,
        OverviewPlayer player,
        PlayerMatch match
) {}
