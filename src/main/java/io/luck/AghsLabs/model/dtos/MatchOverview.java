package io.luck.AghsLabs.model.dtos;

import io.luck.AghsLabs.model.Enums.Faction;
import io.luck.AghsLabs.model.Enums.GameMode;
import io.luck.AghsLabs.model.dtos.PlayerOverviewDtos.HeroSummary;
import lombok.Builder;

import java.util.List;

/** A match without a point of view: who played and who won. The winner comes first in {@code teams}. */
@Builder
public record MatchOverview(
        Long matchId,
        Long startTime,
        Long durationSeconds,
        GameMode gameMode,
        String leagueName,
        List<Team> teams
) {

    @Builder
    public record Team(
            Faction side,
            String name,
            boolean winner,
            Integer score,
            List<Player> players
    ) {}

    /** {@code accountId} is null for a player who hides their matches. */
    public record Player(
            Long accountId,
            HeroSummary hero
    ) {}
}
