package io.luck.AghsLabs.service;

import io.luck.AghsLabs.exception.BadRequestException;
import io.luck.AghsLabs.exception.ResourceNotFoundException;
import io.luck.AghsLabs.model.LearnCursor;
import io.luck.AghsLabs.model.ProWinFilter;
import io.luck.AghsLabs.model.entity.Hero;
import io.luck.AghsLabs.model.entity.ProMatch;
import io.luck.AghsLabs.model.entity.ProMatchPlayer;
import io.luck.AghsLabs.model.entity.ProPlayer;
import io.luck.AghsLabs.repository.HeroRepository;
import io.luck.AghsLabs.repository.ProMatchPlayerRepository;
import io.luck.AghsLabs.repository.ProMatchRepository;
import io.luck.AghsLabs.repository.ProPlayerRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ProWinSearchServiceTest {

    private static final Instant NEW_YEAR = Instant.parse("2026-01-01T00:00:00Z");

    @Autowired
    private ProMatchRepository matches;
    @Autowired
    private ProMatchPlayerRepository entries;
    @Autowired
    private ProPlayerRepository pros;
    @Autowired
    private HeroRepository heroes;
    @Autowired
    private EntityManager entityManager;

    private final LearnService learn = mock(LearnService.class);
    private final OlderProWinsService older = mock(OlderProWinsService.class);
    /** The "match-player" of every entry that was asked to be shown, in order. */
    private final List<String> shown = new ArrayList<>();
    private ProWinSearchService service;

    @BeforeEach
    void storeProsAndHeroes() {
        for (long id = 1; id <= 3; id++) {
            var pro = new ProPlayer();
            pro.setAccountId(id);
            pros.save(pro);
            var hero = new Hero();
            hero.setId(id);
            heroes.save(hero);
        }
        heroes.flush();
        when(learn.toProMatches(any())).thenAnswer(call -> {
            List<ProMatchPlayer> page = call.getArgument(0);
            page.forEach(entry -> shown.add(entry.getId().getMatchId() + "-" + entry.getId().getProPlayerId()));
            return List.of();
        });
        service = new ProWinSearchService(entries, pros, learn, older);
    }

    @Test
    void teammatesAtTheEndOfAPageAreNeitherLostNorRepeated() {
        // Matches 4 and 3 were played at the same time, and three pros won each.
        for (long match = 1; match <= 4; match++) {
            for (long pro = 1; pro <= 3; pro++) store(match, Math.min(match, 3), pro, 1, 1);
        }
        var filter = new ProWinFilter(1, 0, 0);

        var first = service.search(filter);
        var second = service.more(filter, LearnCursor.parse(first.next()));

        assertEquals(List.of("4-3", "4-2", "4-1", "3-3", "3-2", "3-1",
                "2-3", "2-2", "2-1", "1-3", "1-2", "1-1"), shown);
        assertNull(second.next());

        var sample = entries.findNewestByPosition(1, PageRequest.of(0, 6));
        assertEquals(shown.subList(0, 6), sample.stream()
                .map(entry -> entry.getId().getMatchId() + "-" + entry.getId().getProPlayerId()).toList());
    }

    @Test
    void aPageCanEndBetweenTeammates() {
        for (long match = 1; match <= 4; match++) {
            store(match, match, 1, 1, 1);
            store(match, match, 2, 1, 1);
        }
        store(5, 5, 1, 1, 1);

        service.more(new ProWinFilter(1, 0, 0), null);

        assertEquals(List.of("2-1", "1-2", "1-1"), shown);
    }

    @Test
    void filtersAreCombined() {
        store(1, 1, 1, 1, 1);
        store(2, 2, 1, 2, 1);
        store(3, 3, 2, 2, 1);
        store(4, 4, 1, 2, 2);

        service.search(new ProWinFilter(1, 2, 1));
        assertEquals(List.of("2-1"), shown);

        shown.clear();
        service.search(new ProWinFilter(0, 2, 0));
        assertEquals(List.of("4-1", "3-2", "2-1"), shown);

        shown.clear();
        service.search(new ProWinFilter(1, 0, 1));
        assertEquals(List.of("2-1", "1-1"), shown);
    }

    @Test
    void openDotaFollowsTheStoredWinsOnlyForAPlayer() {
        store(1, 1, 1, 1, 1);
        var filter = new ProWinFilter(1, 0, 1);
        var start = LearnCursor.FIRST_ON_OPENDOTA;
        when(older.find(filter, start)).thenReturn(
                new ProWinSearchService.Wins(List.of(), new LearnCursor.OnOpenDota(5)));

        assertNull(service.search(new ProWinFilter(1, 0, 0)).next());
        assertNull(service.more(new ProWinFilter(1, 0, 0), null).next());
        var first = service.search(filter);
        verifyNoInteractions(older);

        assertEquals("o-5", service.more(filter, LearnCursor.parse(first.next())).next());
        verify(older).find(filter, start);
        assertThrows(BadRequestException.class, () -> service.more(new ProWinFilter(1, 0, 0), start));
    }

    @Test
    void anUnknownPlayerIsNotFound() {
        assertThrows(ResourceNotFoundException.class, () -> service.search(new ProWinFilter(1, 0, 99)));
        assertThrows(ResourceNotFoundException.class,
                () -> service.more(new ProWinFilter(1, 0, 99), LearnCursor.FIRST_ON_OPENDOTA));
        verifyNoInteractions(older);
    }

    private void store(long matchId, long date, long proId, long heroId, int position) {
        if (!matches.existsById(matchId)) matches.saveAndFlush(new ProMatch(matchId, NEW_YEAR.plusSeconds(date)));
        entries.saveAndFlush(new ProMatchPlayer(matchId, proId, heroId, position));
        entityManager.clear();
    }
}
