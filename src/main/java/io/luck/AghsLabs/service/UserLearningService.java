package io.luck.AghsLabs.service;

import io.luck.AghsLabs.exception.BadRequestException;
import io.luck.AghsLabs.model.Enums.LearningType;
import io.luck.AghsLabs.model.dtos.LearningDtos.LearningRequest;
import io.luck.AghsLabs.model.dtos.LearningDtos.PlayerLearning;
import io.luck.AghsLabs.model.dtos.PlayerOverviewDtos.HeroSummary;
import io.luck.AghsLabs.model.entity.Hero;
import io.luck.AghsLabs.model.entity.Learning;
import io.luck.AghsLabs.model.entity.UserLearning;
import io.luck.AghsLabs.repository.HeroRepository;
import io.luck.AghsLabs.repository.LearningRepository;
import io.luck.AghsLabs.repository.UserLearningRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** The heroes and roles each player is learning. */
@Service
public class UserLearningService {

    private final LearningRepository learningRepository;
    private final UserLearningRepository userLearningRepository;
    private final HeroRepository heroRepository;
    private final TransactionTemplate separateTransaction;

    public UserLearningService(LearningRepository learningRepository,
                               UserLearningRepository userLearningRepository,
                               HeroRepository heroRepository,
                               PlatformTransactionManager transactionManager) {
        this.learningRepository = learningRepository;
        this.userLearningRepository = userLearningRepository;
        this.heroRepository = heroRepository;
        this.separateTransaction = new TransactionTemplate(transactionManager);
        this.separateTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** Newest first. */
    @Transactional(readOnly = true)
    public List<PlayerLearning> getLearnings(Long accountId) {
        return userLearningRepository.findNewestByAccount(accountId).stream()
                .map(UserLearningService::toPlayerLearning)
                .toList();
    }

    /** Adding something the player already learns changes nothing. */
    @Transactional
    public PlayerLearning add(Long accountId, LearningRequest request) {
        validate(request);
        Learning learning = find(request).orElseGet(() -> {
            insertUnlessPresent(() -> learningRepository.saveAndFlush(create(request)));
            return find(request).orElseThrow();
        });

        var key = new UserLearning.Key(accountId, learning.getLearningId());
        if (!userLearningRepository.existsById(key)) {
            insertUnlessPresent(() -> userLearningRepository.saveAndFlush(
                    new UserLearning(accountId, learning.getLearningId(), Instant.now())));
        }
        return toPlayerLearning(userLearningRepository.findById(key).orElseThrow());
    }

    @Transactional
    public void remove(Long accountId, Long learningId) {
        userLearningRepository.deleteIfPresent(new UserLearning.Key(accountId, learningId));
    }

    /**
     * Another request may insert the same row first. The failed insert gets its own transaction, so the
     * surrounding one can go on and read that row.
     */
    private void insertUnlessPresent(Runnable insert) {
        try {
            separateTransaction.executeWithoutResult(status -> insert.run());
        } catch (DataIntegrityViolationException exception) {
            // The row is there now. If it failed for another reason, reading it back fails too.
        }
    }

    private void validate(LearningRequest request) {
        if (request.type() == null) throw new BadRequestException("type is required");
        boolean valid = request.type() == LearningType.HERO
                ? request.heroId() != null && request.role() == null
                : request.role() != null && request.heroId() == null;
        if (!valid) throw new BadRequestException("Pass heroId for a hero, or role for a role");
        if (request.type() == LearningType.HERO && !heroRepository.existsById(request.heroId()))
            throw new BadRequestException("Hero " + request.heroId() + " does not exist");
    }

    private Optional<Learning> find(LearningRequest request) {
        return request.type() == LearningType.HERO
                ? learningRepository.findByHeroId(request.heroId())
                : learningRepository.findByRole(request.role());
    }

    private Learning create(LearningRequest request) {
        return request.type() == LearningType.HERO
                ? Learning.ofHero(heroRepository.getReferenceById(request.heroId()))
                : Learning.ofRole(request.role());
    }

    private static PlayerLearning toPlayerLearning(UserLearning entry) {
        Learning learning = entry.getLearning();
        Hero hero = learning.getHero();
        return PlayerLearning.builder()
                .learningId(learning.getLearningId())
                .type(learning.getType())
                .hero(hero == null ? null : HeroSummary.builder()
                        .id(hero.getId())
                        .localizedName(hero.getLocalizedName())
                        .image(hero.getImage())
                        .build())
                .role(learning.getRole())
                .createdAt(entry.getCreatedAt())
                .build();
    }
}
