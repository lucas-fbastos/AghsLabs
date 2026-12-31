package io.luck.AghsLabs.service;

import io.luck.AghsLabs.model.dtos.LikedMatchDtos.SavedMatch;
import io.luck.AghsLabs.model.entity.LikedMatch;
import io.luck.AghsLabs.repository.LikedMatchRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Not transactional, because the service relies on each insert having its own transaction. */
@SpringBootTest
@ActiveProfiles("test")
class LikedMatchServiceTest {

    @Autowired
    private LikedMatchService service;
    @Autowired
    private LikedMatchRepository likedMatches;

    @AfterEach
    void clean() {
        likedMatches.deleteAllInBatch();
    }

    @Test
    void newestComesFirst() {
        likedMatches.save(new LikedMatch(1L, 30L, Instant.parse("2026-01-01T00:00:00Z")));
        likedMatches.save(new LikedMatch(1L, 10L, Instant.parse("2026-01-03T00:00:00Z")));
        likedMatches.save(new LikedMatch(1L, 20L, Instant.parse("2026-01-02T00:00:00Z")));

        assertEquals(List.of(10L, 20L, 30L), ids(1L));
    }

    @Test
    void savingAgainChangesNothing() {
        service.add(1L, 10L);
        SavedMatch stored = service.getLikedMatches(1L).getFirst();

        assertEquals(stored, service.add(1L, 10L));
        assertEquals(1, likedMatches.count());
    }

    @Test
    void playersHaveTheirOwnList() {
        service.add(1L, 10L);
        service.add(2L, 10L);

        service.remove(1L, 10L);
        service.remove(1L, 10L);

        assertEquals(List.of(), ids(1L));
        assertEquals(List.of(10L), ids(2L));
    }

    @Test
    void savingTheSameMatchAtOnceSucceedsEveryTime() throws Exception {
        int requests = 4;
        var barrier = new CyclicBarrier(requests);
        Callable<Long> add = () -> {
            barrier.await();
            return service.add(1L, 10L).matchId();
        };
        List<Future<Long>> added = new ArrayList<>();
        try (var executor = Executors.newFixedThreadPool(requests)) {
            for (int request = 0; request < requests; request++) added.add(executor.submit(add));
            for (var result : added) assertEquals(10L, result.get());
        }
        assertEquals(1, likedMatches.count());
    }

    private List<Long> ids(Long accountId) {
        return service.getLikedMatches(accountId).stream().map(SavedMatch::matchId).toList();
    }
}
