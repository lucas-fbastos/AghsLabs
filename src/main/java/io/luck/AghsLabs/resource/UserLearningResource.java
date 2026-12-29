package io.luck.AghsLabs.resource;

import io.luck.AghsLabs.exception.BadRequestException;
import io.luck.AghsLabs.model.dtos.LearningDtos.LearningRequest;
import io.luck.AghsLabs.model.dtos.LearningDtos.PlayerLearning;
import io.luck.AghsLabs.service.UserLearningService;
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
@RequestMapping("/player/{accountId}/learnings")
public class UserLearningResource {

    private final UserLearningService userLearningService;

    public UserLearningResource(UserLearningService userLearningService) {
        this.userLearningService = userLearningService;
    }

    @GetMapping
    public List<PlayerLearning> getLearnings(@PathVariable Long accountId) {
        requireAccount(accountId);
        return userLearningService.getLearnings(accountId);
    }

    @PostMapping
    public PlayerLearning addLearning(@PathVariable Long accountId, @RequestBody LearningRequest request) {
        requireAccount(accountId);
        return userLearningService.add(accountId, request);
    }

    @DeleteMapping("/{learningId}")
    public ResponseEntity<Void> removeLearning(@PathVariable Long accountId, @PathVariable Long learningId) {
        requireAccount(accountId);
        userLearningService.remove(accountId, learningId);
        return ResponseEntity.noContent().build();
    }

    private static void requireAccount(Long accountId) {
        if (accountId <= 0) throw new BadRequestException("accountId must be positive");
    }
}
