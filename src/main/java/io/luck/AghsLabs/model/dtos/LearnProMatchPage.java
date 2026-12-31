package io.luck.AghsLabs.model.dtos;

import lombok.Builder;

import java.util.List;

/** {@code next} is the cursor of the page after this one, or null when nothing is left. */
@Builder
public record LearnProMatchPage(
        List<LearnProMatch> matches,
        String next
) {}
