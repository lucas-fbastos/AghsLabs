package io.luck.AghsLabs.resource;

import io.luck.AghsLabs.exception.BadRequestException;
import io.luck.AghsLabs.model.HeroStats;
import io.luck.AghsLabs.model.dtos.PlayerOverviewDtos.PlayerOverview;
import io.luck.AghsLabs.model.entity.Player;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaHeroStats;
import io.luck.AghsLabs.service.PlayerOverviewService;
import io.luck.AghsLabs.service.PlayerService;
import io.luck.AghsLabs.service.PlayerStatsCalculator;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/player")
public class PlayerResource {

    public static final int MAX_MATCH_LIMIT = PlayerStatsCalculator.WINDOW_SIZE;

    private final PlayerService playerService;
    private final PlayerOverviewService playerOverviewService;

    public PlayerResource(PlayerService playerService, PlayerOverviewService playerOverviewService) {
        this.playerService = playerService;
        this.playerOverviewService = playerOverviewService;
    }

    @GetMapping("/{playerId}")
    public ResponseEntity<Player> getPlayerById(@PathVariable Long playerId){
        Player player = playerService.getPlayerById(playerId);
        if (player!=null){
            return ResponseEntity.ok(player);
        }else{
            return ResponseEntity.notFound().build();
        }
    }

    @GetMapping("/{playerId}/overview")
    public PlayerOverview getPlayerOverview(@PathVariable Long playerId,
                                            @RequestParam(defaultValue = "20") int matchLimit){
        if (playerId <= 0) {
            throw new BadRequestException("playerId must be positive");
        }
        if (matchLimit < 1 || matchLimit > MAX_MATCH_LIMIT) {
            throw new BadRequestException("matchLimit must be between 1 and " + MAX_MATCH_LIMIT);
        }
        return playerOverviewService.getOverview(playerId, matchLimit);
    }

    @GetMapping("/{playerId}/heroes")
    public ResponseEntity<List<HeroStats>> getPlayerHeroes(@PathVariable Long playerId,
                                                                   @RequestParam(defaultValue = "3") Integer pageSize,
                                                                   @RequestParam(defaultValue = "0") Integer page){
        List<HeroStats> list = playerService.getPlayerHeroes(playerId,pageSize,page);
        if(!list.isEmpty())
            return ResponseEntity.ok(list);
        else
            return ResponseEntity.notFound().build();

    }

}
