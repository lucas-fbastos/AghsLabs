package io.luck.AghsLabs.model.mapper;

import io.luck.AghsLabs.model.dtos.PlayerOverviewDtos.HeroSummary;
import io.luck.AghsLabs.model.entity.Hero;

import java.util.Map;

public final class HeroMapper {

    private HeroMapper() {}

    public static HeroSummary toSummary(Hero hero) {
        return hero == null ? null : toSummary(hero.getId(), hero);
    }

    /** Null when no hero was picked. A hero that is not stored yet keeps its ID, without a name and image. */
    public static HeroSummary toSummary(Long heroId, Map<Long, Hero> heroesById) {
        return isPicked(heroId) ? toSummary(heroId, heroesById.get(heroId)) : null;
    }

    /** OpenDota uses hero 0 when no hero was picked. */
    public static boolean isPicked(Long heroId) {
        return heroId != null && heroId > 0;
    }

    private static HeroSummary toSummary(Long heroId, Hero hero) {
        return HeroSummary.builder()
                .id(heroId)
                .localizedName(hero == null ? null : hero.getLocalizedName())
                .image(hero == null ? null : hero.getImage())
                .build();
    }
}
