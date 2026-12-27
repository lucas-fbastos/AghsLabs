package io.luck.AghsLabs.model.dtos;

import io.luck.AghsLabs.model.Enums.Faction;
import lombok.Builder;

import java.util.List;

/** Everything the match page needs worked out. Players are referred to by their slot. */
@Builder
public record MatchInsights(
        Faction winner,
        List<TeamInsight> teams,
        List<Highlight> highlights,
        List<PlayerBars> bars,
        List<Integer> coreMvps,
        List<Integer> supportMvps,
        List<RepeatedItem> repeatedItems
) {

    /** {@code playerSlots} are ordered by kills, highest first. */
    @Builder
    public record TeamInsight(
            Faction side,
            String name,
            boolean winner,
            Integer score,
            Totals totals,
            List<Integer> playerSlots
    ) {}

    public record Totals(
            long kills,
            long deaths,
            long assists,
            long heroDamage,
            long netWorth
    ) {}

    public enum HighlightType {
        MOST_KILLS,
        MOST_DAMAGE,
        TOP_HEALER,
        TOP_TANK,
        RICHEST
    }

    /** Has more than one slot when players tie. */
    public record Highlight(
            HighlightType type,
            long value,
            List<Integer> playerSlots
    ) {}

    /** Each value goes from 0 to 1, where 1 is the best in the match. */
    public record PlayerBars(
            Integer playerSlot,
            double kills,
            double heroDamage,
            double netWorth
    ) {}

    public record RepeatedItem(
            Long itemId,
            String name,
            String image,
            int count
    ) {}
}
