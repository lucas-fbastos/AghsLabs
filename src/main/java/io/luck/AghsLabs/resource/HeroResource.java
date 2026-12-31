package io.luck.AghsLabs.resource;

import io.luck.AghsLabs.exception.BadRequestException;
import io.luck.AghsLabs.model.dtos.PopularItemDtos.HeroPopularItems;
import io.luck.AghsLabs.model.entity.Hero;
import io.luck.AghsLabs.service.HeroItemService;
import io.luck.AghsLabs.service.HeroService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/heroes")
public class HeroResource {

    private final HeroService heroService;
    private final HeroItemService heroItemService;

    public HeroResource(HeroService heroService, HeroItemService heroItemService) {
        this.heroService = heroService;
        this.heroItemService = heroItemService;
    }

    @GetMapping
    public ResponseEntity<List<Hero>> getAll(){
        List<Hero> heroes = heroService.getAll();
        if(!heroes.isEmpty())
            return ResponseEntity.ok(heroes);
        else
            return ResponseEntity.notFound().build();
    }

    @GetMapping("/{id}")
    public ResponseEntity<Hero> getById(@PathVariable Long id){
        Hero hero = heroService.getHeroById(id);
        if(hero!=null)
            return ResponseEntity.ok(hero);
        else
            return ResponseEntity.notFound().build();
    }

    /** What professional players buy on the hero in each phase of the game, most common first. */
    @GetMapping("/{id}/popular-items")
    public HeroPopularItems getPopularItems(@PathVariable Long id) {
        if (id <= 0) throw new BadRequestException("id must be positive");
        return heroItemService.getPopularItems(id);
    }
}
