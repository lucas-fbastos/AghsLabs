package io.luck.AghsLabs.service;

import io.luck.AghsLabs.exception.ResourceNotFoundException;
import io.luck.AghsLabs.model.dtos.PopularItemDtos.ItemDetails;
import io.luck.AghsLabs.model.dtos.PopularItemDtos.PopularItem;
import io.luck.AghsLabs.model.entity.Hero;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaItemPopularity;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaHeroDataService;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class HeroItemServiceTest {

    private final HeroService heroService = mock(HeroService.class);
    private final ItemService itemService = mock(ItemService.class);
    private final OpenDotaHeroDataService heroDataService = mock(OpenDotaHeroDataService.class);
    private final HeroItemService service = new HeroItemService(heroService, itemService, heroDataService);

    @Test
    void addsTheStoredDetailsToThePopularItems() {
        var blink = ItemDetails.builder().itemId(1L).name("Blink Dagger").build();
        when(heroService.getHeroById(2L)).thenReturn(new Hero());
        when(heroDataService.getItemPopularity(2L))
                .thenReturn(OpenDotaItemPopularity.builder().midGameItems(Map.of(1L, 12)).build());
        when(itemService.getDetailsByIds(Set.of(1L))).thenReturn(Map.of(1L, blink));

        assertEquals(List.of(new PopularItem(12, blink)), service.getPopularItems(2L).midGame());
    }

    @Test
    void anUnknownHeroCostsNoOpenDotaCall() {
        assertThrows(ResourceNotFoundException.class, () -> service.getPopularItems(999L));

        verifyNoInteractions(heroDataService);
    }
}
