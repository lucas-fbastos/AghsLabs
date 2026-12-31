package io.luck.AghsLabs.resource;

import io.luck.AghsLabs.exception.BadRequestException;
import io.luck.AghsLabs.model.dtos.LikedMatchDtos.LikeRequest;
import io.luck.AghsLabs.model.dtos.LikedMatchDtos.SavedMatch;
import io.luck.AghsLabs.service.LikedMatchService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Open to everyone until there is a real login; then only the player may use it. */
@RestController
@RequestMapping("/player/{accountId}/liked-matches")
public class LikedMatchResource {

    private final LikedMatchService likedMatchService;

    public LikedMatchResource(LikedMatchService likedMatchService) {
        this.likedMatchService = likedMatchService;
    }

    @GetMapping
    public List<SavedMatch> getLikedMatches(@PathVariable Long accountId) {
        requirePositive("accountId", accountId);
        return likedMatchService.getLikedMatches(accountId);
    }

    @PostMapping
    public SavedMatch addLikedMatch(@PathVariable Long accountId, @RequestBody LikeRequest request) {
        requirePositive("accountId", accountId);
        requirePositive("matchId", request.matchId());
        return likedMatchService.add(accountId, request.matchId());
    }

    @DeleteMapping("/{matchId}")
    public ResponseEntity<Void> removeLikedMatch(@PathVariable Long accountId, @PathVariable Long matchId) {
        requirePositive("accountId", accountId);
        requirePositive("matchId", matchId);
        likedMatchService.remove(accountId, matchId);
        return ResponseEntity.noContent().build();
    }

    private static void requirePositive(String name, Long id) {
        if (id == null || id <= 0) throw new BadRequestException(name + " must be positive");
    }
}
