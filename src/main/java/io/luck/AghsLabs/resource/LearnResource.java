package io.luck.AghsLabs.resource;

import io.luck.AghsLabs.exception.BadRequestException;
import io.luck.AghsLabs.model.dtos.LearnPlayerMatches;
import io.luck.AghsLabs.model.dtos.LearnProMatch;
import io.luck.AghsLabs.service.LearnService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/learn")
public class LearnResource {

    private final LearnService learnService;

    public LearnResource(LearnService learnService) {
        this.learnService = learnService;
    }

    /** Newest first. Empty while no win was collected yet. */
    @GetMapping("/pro-matches")
    public List<LearnProMatch> getProMatches(@RequestParam(required = false) Integer position,
                                             @RequestParam(required = false) Long heroId) {
        if ((position == null) == (heroId == null)) {
            throw new BadRequestException("Pass either position or heroId");
        }
        if (heroId != null) {
            if (heroId <= 0) throw new BadRequestException("heroId must be positive");
            return learnService.getProMatchesByHero(heroId);
        }
        if (position < 1 || position > 5) throw new BadRequestException("position must be between 1 and 5");
        return learnService.getProMatchesByPosition(position);
    }

    /** The player's own matches with a hero, to compare with one of a professional player. Newest first. */
    @GetMapping("/players/{accountId}/matches")
    public LearnPlayerMatches getPlayerMatches(@PathVariable Long accountId, @RequestParam Long heroId) {
        if (accountId <= 0) throw new BadRequestException("accountId must be positive");
        if (heroId <= 0) throw new BadRequestException("heroId must be positive");
        return learnService.getPlayerMatches(accountId, heroId);
    }
}
