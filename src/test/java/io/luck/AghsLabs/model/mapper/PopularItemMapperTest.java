package io.luck.AghsLabs.model.mapper;

import io.luck.AghsLabs.model.dtos.PopularItemDtos.ItemDetails;
import io.luck.AghsLabs.model.dtos.PopularItemDtos.PopularItem;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaItemPopularity;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PopularItemMapperTest {

    private final Map<Long, ItemDetails> stored = LongStream.rangeClosed(1, 8)
            .mapToObj(id -> ItemDetails.builder().itemId(id).build())
            .collect(Collectors.toMap(ItemDetails::itemId, Function.identity()));

    @Test
    void keepsTheMostBoughtStoredItemsOfAPhase() {
        var popularity = OpenDotaItemPopularity.builder()
                .startGameItems(Map.of(1L, 5, 2L, 90, 3L, 40, 4L, 40, 5L, 7, 6L, 6, 7L, 1, 8L, 8, 99L, 500))
                .build();

        var items = PopularItemMapper.toHeroPopularItems(popularity, stored);

        assertEquals(List.of(2L, 3L, 4L, 8L, 5L, 6L),
                items.startGame().stream().map(PopularItem::item).map(ItemDetails::itemId).toList());
        assertEquals(90, items.startGame().getFirst().count());
        assertEquals(List.of(), items.lateGame());
    }

    @Test
    void collectsTheItemIdsOfAllPhasesThatArePresent() {
        var popularity = OpenDotaItemPopularity.builder()
                .startGameItems(Map.of(1L, 5)).lateGameItems(Map.of(1L, 2, 3L, 4)).build();

        assertEquals(Set.of(1L, 3L), PopularItemMapper.itemIds(popularity));
    }
}
