package io.luck.AghsLabs.model.mapper;

import io.luck.AghsLabs.model.dtos.PopularItemDtos.HeroPopularItems;
import io.luck.AghsLabs.model.dtos.PopularItemDtos.ItemDetails;
import io.luck.AghsLabs.model.dtos.PopularItemDtos.PopularItem;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaItemPopularity;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class PopularItemMapper {

    static final int ITEMS_PER_PHASE = 6;
    private static final Comparator<Map.Entry<Long, Integer>> MOST_BOUGHT =
            Map.Entry.<Long, Integer>comparingByValue(Comparator.reverseOrder())
                    .thenComparing(Map.Entry.comparingByKey());

    private PopularItemMapper() {}

    public static Set<Long> itemIds(OpenDotaItemPopularity popularity) {
        return Stream.of(popularity.startGameItems(), popularity.earlyGameItems(),
                        popularity.midGameItems(), popularity.lateGameItems())
                .filter(Objects::nonNull)
                .flatMap(counts -> counts.keySet().stream())
                .collect(Collectors.toUnmodifiableSet());
    }

    /** Leaves out items that are not in {@code itemsById}, since there is nothing to show for them. */
    public static HeroPopularItems toHeroPopularItems(OpenDotaItemPopularity popularity,
                                                      Map<Long, ItemDetails> itemsById) {
        return HeroPopularItems.builder()
                .startGame(toPhase(popularity.startGameItems(), itemsById))
                .earlyGame(toPhase(popularity.earlyGameItems(), itemsById))
                .midGame(toPhase(popularity.midGameItems(), itemsById))
                .lateGame(toPhase(popularity.lateGameItems(), itemsById))
                .build();
    }

    private static List<PopularItem> toPhase(Map<Long, Integer> counts, Map<Long, ItemDetails> itemsById) {
        if (counts == null) return List.of();
        return counts.entrySet().stream()
                .filter(entry -> itemsById.containsKey(entry.getKey()))
                .sorted(MOST_BOUGHT)
                .limit(ITEMS_PER_PHASE)
                .map(entry -> PopularItem.builder()
                        .count(entry.getValue())
                        .item(itemsById.get(entry.getKey()))
                        .build())
                .toList();
    }
}
