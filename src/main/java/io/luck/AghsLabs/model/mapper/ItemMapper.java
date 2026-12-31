package io.luck.AghsLabs.model.mapper;

import io.luck.AghsLabs.model.dtos.ComparisonDtos.ItemSummary;
import io.luck.AghsLabs.model.dtos.PopularItemDtos.ItemAbilityDetails;
import io.luck.AghsLabs.model.dtos.PopularItemDtos.ItemDetails;
import io.luck.AghsLabs.model.entity.Item;
import io.luck.AghsLabs.model.entity.ItemAttribute;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class ItemMapper {

    private ItemMapper() {}

    /** Leaves out empty slots; each item keeps the number of its slot. */
    public static List<ItemSummary> toSummaries(List<Long> itemIds, Map<Long, Item> itemsById) {
        if (itemIds == null) return List.of();
        List<ItemSummary> items = new ArrayList<>();
        for (int slot = 0; slot < itemIds.size(); slot++) {
            Long itemId = itemIds.get(slot);
            if (itemId == null || itemId <= 0) continue;
            Item item = itemsById.get(itemId);
            items.add(ItemSummary.builder()
                    .slot(slot)
                    .itemId(itemId)
                    .name(item == null ? null : item.getName())
                    .image(item == null ? null : item.getImage())
                    .build());
        }
        return List.copyOf(items);
    }

    /** Reads the attributes and abilities, so the item must still be attached or have them loaded. */
    public static ItemDetails toDetails(Item item) {
        return ItemDetails.builder()
                .itemId(item.getItemId())
                .name(item.getName())
                .image(item.getImage())
                .cost(item.getCost())
                .cooldown(item.getCd())
                .attributes(toAttributeTexts(item.getAttributes()))
                .abilities(item.getAbilities() == null ? List.of() : item.getAbilities().stream()
                        .map(ability -> ItemAbilityDetails.builder()
                                .type(ability.getType())
                                .title(ability.getTitle())
                                .description(ability.getDescription())
                                .build())
                        .toList())
                .notes(item.getNotes())
                .lore(item.getLore())
                .build();
    }

    /** Leaves out attributes without a header, which are internal numbers of the game. */
    private static List<String> toAttributeTexts(List<ItemAttribute> attributes) {
        if (attributes == null) return List.of();
        return attributes.stream()
                .filter(attribute -> attribute.getHeader() != null && attribute.getValue() != null)
                .map(attribute -> attribute.getHeader().replace("{value}", attribute.getValue()))
                .toList();
    }
}
