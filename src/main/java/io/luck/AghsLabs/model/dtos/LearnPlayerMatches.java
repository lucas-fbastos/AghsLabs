package io.luck.AghsLabs.model.dtos;

import io.luck.AghsLabs.model.dtos.PlayerOverviewDtos.PlayerMatch;
import lombok.Builder;

import java.util.List;

/**
 * Recent matches of a player with one hero, newest first. {@code patch} is the name of the patch they were
 * played on, and {@code olderPatch} is true when the latest patch had none, so the one before it was used.
 */
@Builder
public record LearnPlayerMatches(
        String patch,
        boolean olderPatch,
        List<PlayerMatch> matches
) {}
