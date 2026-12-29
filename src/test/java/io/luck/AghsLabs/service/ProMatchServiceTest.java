package io.luck.AghsLabs.service;

import io.luck.AghsLabs.model.entity.Hero;
import io.luck.AghsLabs.model.entity.ProMatch;
import io.luck.AghsLabs.model.entity.ProMatchPlayer;
import io.luck.AghsLabs.model.entity.ProPlayer;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaMatchPlayer;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerMatchDetails;
import io.luck.AghsLabs.repository.HeroRepository;
import io.luck.AghsLabs.repository.ProMatchPlayerRepository;
import io.luck.AghsLabs.repository.ProMatchRepository;
import io.luck.AghsLabs.repository.ProPlayerRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ProMatchServiceTest {

    private static final PageRequest PAGE = PageRequest.of(0, 2);

    @Autowired
    private ProMatchService service;
    @Autowired
    private ProMatchRepository matches;
    @Autowired
    private ProMatchPlayerRepository entries;
    @Autowired
    private ProPlayerRepository pros;
    @Autowired
    private HeroRepository heroes;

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
    }

    @Test
    void everyKnownProOfTheWinningTeamIsStored() {
        assertTrue(service.save(match(10L, 100L,
                player(1L, 0, 1L, 1), player(2L, 1, 2L, 9), player(99L, 2, 3L, 3), player(null, 3, 3L, 4),
                player(3L, 128, 3L, 1))));
        entries.flush();

        assertEquals(Instant.ofEpochSecond(100), matches.findById(10L).orElseThrow().getMatchDate());
        var first = entries.findById(new ProMatchPlayer.Key(10L, 1L)).orElseThrow();
        assertEquals(1L, first.getHeroId());
        assertEquals(1, first.getPosition());
        // An impossible position is not kept, but the hero still is.
        assertEquals(null, entries.findById(new ProMatchPlayer.Key(10L, 2L)).orElseThrow().getPosition());
        assertEquals(2, entries.count());
    }

    @Test
    void matchIsStoredOnce() {
        assertTrue(service.save(match(10L, 100L, player(1L, 0, 1L, 1))));
        assertFalse(service.save(match(10L, 100L, player(1L, 0, 1L, 1))));
        assertTrue(service.isStored(10L));
    }

    @ParameterizedTest
    @CsvSource({"1,,false", "1,0,false", "1,55,true", "2,,true", "7,0,true"})
    void practiceLobbiesNeedALeague(Integer lobby, Long league, boolean stored) {
        var match = OpenDotaPlayerMatchDetails.builder().matchId(10L).version(22).startTime(100L).radiantWin(true)
                .lobbyType(lobby).leagueId(league).players(List.of(player(1L, 0, 1L, 1))).build();

        assertEquals(stored, service.save(match));
    }

    @Test
    void unusableMatchesAreNotStored() {
        assertFalse(service.save(null));
        assertFalse(service.save(OpenDotaPlayerMatchDetails.builder().matchId(10L).startTime(100L)
                .radiantWin(true).players(List.of(player(1L, 0, 1L, 1))).build()));
        assertFalse(service.save(match(11L, 100L, player(1L, 128, 1L, 1))));
        assertFalse(service.save(match(12L, 100L, player(1L, 0, 999L, 1))));
        assertEquals(0, matches.count());
    }

    @Test
    void entriesAreFoundByPositionAndHeroNewestFirst() {
        matches.saveAll(List.of(new ProMatch(1L, Instant.ofEpochSecond(1)), new ProMatch(2L, Instant.ofEpochSecond(3)),
                new ProMatch(3L, Instant.ofEpochSecond(2)), new ProMatch(4L, Instant.ofEpochSecond(4))));
        entries.saveAllAndFlush(List.of(
                new ProMatchPlayer(1L, 1L, 1L, 1), new ProMatchPlayer(2L, 1L, 1L, 1),
                new ProMatchPlayer(3L, 2L, 2L, 1), new ProMatchPlayer(4L, 1L, 1L, 2)));

        assertEquals(List.of(2L, 3L), matchIds(entries.findNewestByPosition(1, PAGE)));
        assertEquals(List.of(4L, 2L), matchIds(entries.findNewestByHero(1L, PAGE)));
        assertEquals(List.of(), entries.findNewestByHero(3L, PAGE));
    }

    private static List<Long> matchIds(List<ProMatchPlayer> found) {
        return found.stream().map(entry -> entry.getId().getMatchId()).toList();
    }

    private static OpenDotaPlayerMatchDetails match(Long id, Long startTime, OpenDotaMatchPlayer... players) {
        return OpenDotaPlayerMatchDetails.builder().matchId(id).version(22).lobbyType(7).startTime(startTime)
                .radiantWin(true).players(List.of(players)).build();
    }

    private static OpenDotaMatchPlayer player(Long accountId, int slot, Long heroId, Integer position) {
        return OpenDotaMatchPlayer.builder()
                .accountId(accountId).playerSlot(slot).heroId(heroId).positionEst(position).build();
    }
}
