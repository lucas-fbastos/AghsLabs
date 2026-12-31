package io.luck.AghsLabs.model.dtos;

import lombok.Builder;

import java.util.List;

public final class PopularItemDtos {
    private PopularItemDtos() {}

    /** The most bought items of a hero in each phase of the game, most common first. */
    @Builder
    public record HeroPopularItems(
            List<PopularItem> startGame,
            List<PopularItem> earlyGame,
            List<PopularItem> midGame,
            List<PopularItem> lateGame
    ) {}

    /** {@code count} is how often professional players bought the item. */
    @Builder
    public record PopularItem(
            int count,
            ItemDetails item
    ) {}

    /** {@code attributes} are ready to show, such as "+ 10 Strength". */
    @Builder
    public record ItemDetails(
            Long itemId,
            String name,
            String image,
            Integer cost,
            Integer cooldown,
            List<String> attributes,
            List<ItemAbilityDetails> abilities,
            String notes,
            String lore
    ) {}

    /** {@code type} is "active", "passive", "use" and so on. */
    @Builder
    public record ItemAbilityDetails(
            String type,
            String title,
            String description
    ) {}
}
