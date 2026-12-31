package io.luck.AghsLabs.providers.opendota.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;

import java.util.Map;

/** How often professional players bought each item in each phase of the game, by item ID. */
@Builder
public record OpenDotaItemPopularity(
        @JsonProperty("start_game_items") Map<Long, Integer> startGameItems,
        @JsonProperty("early_game_items") Map<Long, Integer> earlyGameItems,
        @JsonProperty("mid_game_items") Map<Long, Integer> midGameItems,
        @JsonProperty("late_game_items") Map<Long, Integer> lateGameItems
) {}
