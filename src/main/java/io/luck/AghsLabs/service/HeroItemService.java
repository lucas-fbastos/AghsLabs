package io.luck.AghsLabs.service;

import io.luck.AghsLabs.exception.ResourceNotFoundException;
import io.luck.AghsLabs.model.dtos.PopularItemDtos.HeroPopularItems;
import io.luck.AghsLabs.model.mapper.PopularItemMapper;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaItemPopularity;
import io.luck.AghsLabs.providers.opendota.service.OpenDotaHeroDataService;
import org.springframework.stereotype.Service;

/** The items professional players buy on a hero. */
@Service
public class HeroItemService {

    private final HeroService heroService;
    private final ItemService itemService;
    private final OpenDotaHeroDataService heroDataService;

    public HeroItemService(HeroService heroService,
                           ItemService itemService,
                           OpenDotaHeroDataService heroDataService) {
        this.heroService = heroService;
        this.itemService = itemService;
        this.heroDataService = heroDataService;
    }

    public HeroPopularItems getPopularItems(long heroId) {
        // First, so an unknown hero does not cost an OpenDota call.
        if (heroService.getHeroById(heroId) == null) {
            throw new ResourceNotFoundException("Hero " + heroId + " was not found");
        }
        OpenDotaItemPopularity popularity = heroDataService.getItemPopularity(heroId);
        if (popularity == null) popularity = OpenDotaItemPopularity.builder().build();
        return PopularItemMapper.toHeroPopularItems(popularity,
                itemService.getDetailsByIds(PopularItemMapper.itemIds(popularity)));
    }
}
