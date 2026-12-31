package io.luck.AghsLabs.resource;

import io.luck.AghsLabs.exception.ResourceNotFoundException;
import io.luck.AghsLabs.model.dtos.PopularItemDtos.HeroPopularItems;
import io.luck.AghsLabs.model.dtos.PopularItemDtos.ItemAbilityDetails;
import io.luck.AghsLabs.model.dtos.PopularItemDtos.ItemDetails;
import io.luck.AghsLabs.model.dtos.PopularItemDtos.PopularItem;
import io.luck.AghsLabs.resource.exceptions.ResourceExceptionHandler;
import io.luck.AghsLabs.service.HeroItemService;
import io.luck.AghsLabs.service.HeroService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class HeroResourceTest {

    private final HeroItemService heroItemService = mock(HeroItemService.class);
    private final MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new HeroResource(mock(HeroService.class), heroItemService))
            .setControllerAdvice(new ResourceExceptionHandler(List.of()))
            .build();

    @Test
    void popularItemsAreGroupedByPhaseWithTheirDetails() throws Exception {
        var blink = ItemDetails.builder().itemId(1L).name("Blink Dagger").cost(2250)
                .attributes(List.of("+ 10 Strength"))
                .abilities(List.of(new ItemAbilityDetails("active", "Blink", "Teleport."))).build();
        when(heroItemService.getPopularItems(2L)).thenReturn(new HeroPopularItems(
                List.of(), List.of(), List.of(new PopularItem(12, blink)), List.of()));

        mvc.perform(get("/heroes/2/popular-items"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.startGame").isEmpty())
                .andExpect(jsonPath("$.midGame[0].count").value(12))
                .andExpect(jsonPath("$.midGame[0].item.name").value("Blink Dagger"))
                .andExpect(jsonPath("$.midGame[0].item.cost").value(2250))
                .andExpect(jsonPath("$.midGame[0].item.attributes[0]").value("+ 10 Strength"))
                .andExpect(jsonPath("$.midGame[0].item.abilities[0].description").value("Teleport."));
    }

    @Test
    void rejectsIdsThatAreNotPositive() throws Exception {
        mvc.perform(get("/heroes/0/popular-items")).andExpect(status().isBadRequest());

        verifyNoInteractions(heroItemService);
    }

    @Test
    void anUnknownHeroIsNotFound() throws Exception {
        when(heroItemService.getPopularItems(999L)).thenThrow(new ResourceNotFoundException("Hero 999 was not found"));

        mvc.perform(get("/heroes/999/popular-items")).andExpect(status().isNotFound());
    }
}
