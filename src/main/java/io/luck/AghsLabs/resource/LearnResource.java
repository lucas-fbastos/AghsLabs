package io.luck.AghsLabs.resource;

import io.luck.AghsLabs.exception.BadRequestException;
import io.luck.AghsLabs.model.dtos.LearnPlayerMatches;
import io.luck.AghsLabs.model.LearnCursor;
import io.luck.AghsLabs.model.ProWinFilter;
import io.luck.AghsLabs.model.dtos.LearnProMatch;
import io.luck.AghsLabs.model.dtos.LearnProMatchPage;
import io.luck.AghsLabs.service.LearnService;
import io.luck.AghsLabs.service.ProWinSearchService;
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
    private final ProWinSearchService proWinSearchService;

    public LearnResource(LearnService learnService, ProWinSearchService proWinSearchService) {
        this.learnService = learnService;
        this.proWinSearchService = proWinSearchService;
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

    /** Stored wins for a position, a hero or both, optionally of one professional player. Newest first. */
    @GetMapping("/pro-matches/search")
    public LearnProMatchPage searchProMatches(@RequestParam(required = false) Integer position,
                                              @RequestParam(required = false) Long heroId,
                                              @RequestParam(required = false) Long proPlayerId) {
        return proWinSearchService.search(toFilter(position, heroId, proPlayerId));
    }

    /**
     * The page after {@code cursor}, or after the first page without one. With a professional player, it goes on
     * with wins on OpenDota once the stored ones run out.
     */
    @GetMapping("/pro-matches/more")
    public LearnProMatchPage getMoreProMatches(@RequestParam(required = false) Integer position,
                                               @RequestParam(required = false) Long heroId,
                                               @RequestParam(required = false) Long proPlayerId,
                                               @RequestParam(required = false) String cursor) {
        return proWinSearchService.more(toFilter(position, heroId, proPlayerId),
                cursor == null ? null : LearnCursor.parse(cursor));
    }

    private static ProWinFilter toFilter(Integer position, Long heroId, Long proPlayerId) {
        if (position == null && heroId == null) throw new BadRequestException("Pass a position, a heroId or both");
        if (position != null && (position < 1 || position > 5)) {
            throw new BadRequestException("position must be between 1 and 5");
        }
        if (heroId != null && heroId <= 0) throw new BadRequestException("heroId must be positive");
        if (proPlayerId != null && proPlayerId <= 0) throw new BadRequestException("proPlayerId must be positive");
        return ProWinFilter.of(position, heroId, proPlayerId);
    }

    /** The player's own matches with a hero, to compare with one of a professional player. Newest first. */
    @GetMapping("/players/{accountId}/matches")
    public LearnPlayerMatches getPlayerMatches(@PathVariable Long accountId, @RequestParam Long heroId) {
        if (accountId <= 0) throw new BadRequestException("accountId must be positive");
        if (heroId <= 0) throw new BadRequestException("heroId must be positive");
        return learnService.getPlayerMatches(accountId, heroId);
    }
}
