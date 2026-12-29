package io.luck.AghsLabs.service;

import io.luck.AghsLabs.exception.BadRequestException;
import io.luck.AghsLabs.model.Enums.LearningRole;
import io.luck.AghsLabs.model.Enums.LearningType;
import io.luck.AghsLabs.model.dtos.LearningDtos.LearningRequest;
import io.luck.AghsLabs.model.dtos.LearningDtos.PlayerLearning;
import io.luck.AghsLabs.model.entity.Hero;
import io.luck.AghsLabs.model.entity.Learning;
import io.luck.AghsLabs.repository.HeroRepository;
import io.luck.AghsLabs.repository.LearningRepository;
import io.luck.AghsLabs.repository.UserLearningRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Not transactional, because the service inserts in transactions of its own. */
@SpringBootTest
@ActiveProfiles("test")
class UserLearningServiceTest {

    private static final LearningRequest AXE = LearningRequest.builder().type(LearningType.HERO).heroId(2L).build();
    private static final LearningRequest MID =
            LearningRequest.builder().type(LearningType.ROLE).role(LearningRole.MID).build();

    @Autowired
    private UserLearningService service;
    @Autowired
    private LearningRepository learnings;
    @Autowired
    private UserLearningRepository userLearnings;
    @Autowired
    private HeroRepository heroes;
    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void storeHero() {
        heroes.save(Hero.builder().id(2L).localizedName("Axe").image("axe.png").roles(List.of()).build());
    }

    @AfterEach
    void clean() {
        userLearnings.deleteAllInBatch();
        learnings.deleteAllInBatch();
        heroes.deleteAllInBatch();
    }

    @Test
    void playerCanLearnSeveralThingsNewestFirst() {
        PlayerLearning hero = service.add(1L, AXE);
        PlayerLearning role = service.add(1L, MID);

        assertEquals("Axe", hero.hero().localizedName());
        assertEquals("axe.png", hero.hero().image());
        assertNull(hero.role());
        assertEquals(LearningRole.MID, role.role());
        assertNull(role.hero());
        assertEquals(List.of(role.learningId(), hero.learningId()), ids(1L));
        assertEquals(List.of(), service.getLearnings(2L));
    }

    @Test
    void addingAgainChangesNothing() {
        PlayerLearning first = service.add(1L, AXE);

        assertEquals(first.learningId(), service.add(1L, AXE).learningId());
        assertEquals(1, userLearnings.count());
        assertEquals(service.getLearnings(1L).getFirst().createdAt(), service.add(1L, AXE).createdAt());
    }

    @Test
    void playersShareTheLearningButNotTheirList() {
        Long learningId = service.add(1L, MID).learningId();
        assertEquals(learningId, service.add(2L, MID).learningId());
        assertEquals(1, learnings.count());

        service.remove(1L, learningId);
        service.remove(1L, learningId);

        assertEquals(List.of(), ids(1L));
        assertEquals(List.of(learningId), ids(2L));
    }

    @Test
    void playersPickingTheSameThingAtOnceAllSucceed() throws Exception {
        int players = 4;
        var barrier = new CyclicBarrier(players);
        List<Future<Long>> added = new ArrayList<>();
        try (var executor = Executors.newFixedThreadPool(players)) {
            for (long account = 1; account <= players; account++) {
                long accountId = account;
                Callable<Long> add = () -> {
                    barrier.await();
                    return service.add(accountId, AXE).learningId();
                };
                added.add(executor.submit(add));
            }
            Long learningId = added.getFirst().get();
            for (var result : added) assertEquals(learningId, result.get());
        }
        assertEquals(1, learnings.count());
        assertEquals(players, userLearnings.count());
    }

    @Test
    void requestMustMatchItsType() {
        var invalid = List.of(
                new LearningRequest(null, 2L, null),
                new LearningRequest(LearningType.HERO, null, null),
                new LearningRequest(LearningType.HERO, null, LearningRole.MID),
                new LearningRequest(LearningType.HERO, 2L, LearningRole.MID),
                new LearningRequest(LearningType.ROLE, 2L, null),
                new LearningRequest(LearningType.HERO, 999L, null));

        for (var request : invalid) assertThrows(BadRequestException.class, () -> service.add(1L, request));
        assertEquals(0, learnings.count());
    }

    @Test
    void databaseRejectsDuplicatesAndMismatches() {
        assertNotEquals(null, learnings.save(Learning.ofRole(LearningRole.MID)).getLearningId());

        assertThrows(DataIntegrityViolationException.class, () -> learnings.save(Learning.ofRole(LearningRole.MID)));
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("insert into public.learning (type, role) values ('HERO', 'CARRY')"));
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("insert into public.learning (type) values ('ROLE')"));
    }

    private List<Long> ids(Long accountId) {
        return service.getLearnings(accountId).stream().map(PlayerLearning::learningId).toList();
    }
}
