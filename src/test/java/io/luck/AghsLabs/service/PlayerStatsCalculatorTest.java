package io.luck.AghsLabs.service;

import io.luck.AghsLabs.model.Enums.GameMode;
import io.luck.AghsLabs.model.dtos.PlayerOverviewDtos.*;
import io.luck.AghsLabs.model.entity.Hero;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerMatchCandidate;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerMatchCandidate.OpenDotaPlayerMatchCandidateBuilder;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static io.luck.AghsLabs.model.dtos.PlayerOverviewDtos.MatchResult.LOSS;
import static io.luck.AghsLabs.model.dtos.PlayerOverviewDtos.MatchResult.WIN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerStatsCalculatorTest {

    private static final long AXE = 2L;
    private static final long LINA = 25L;

    private final PlayerStatsCalculator calculator = new PlayerStatsCalculator();

    @Test
    void matchesAreUniqueAndSortedByStartTimeThenId() {
        var result = calculate(List.of(
                win(1).startTime(100L).build(),
                win(3).startTime(200L).build(),
                win(4).startTime(200L).build(),
                win(3).startTime(200L).build(),
                win(9).startTime(null).build()));

        assertEquals(List.of(4L, 3L, 1L, 9L), result.matches().stream().map(PlayerMatch::matchId).toList());
        assertEquals(4, result.windowMatches());
    }

    @Test
    void currentStreakCountsEqualResultsFromTheNewestMatch() {
        assertEquals(new Streak(LOSS, 2, false, true), calculate(results("LLWL")).currentStreak());
        assertEquals(new Streak(WIN, 1, false, false), calculate(results("WL")).currentStreak());
    }

    @Test
    void streaksSkipUnknownResultsButTheMatchStaysListed() {
        var result = calculate(results("?W?WL"));

        assertEquals(new Streak(WIN, 2, false, true), result.currentStreak());
        assertEquals(5, result.matches().size());
        assertNull(result.matches().getFirst().result());
        assertNull(result.matches().getFirst().heroStreak());
        assertEquals(List.of(WIN, WIN, LOSS), result.recentForm().results());
        assertEquals(3, result.favoriteHeroes().getFirst().games());
    }

    @Test
    void streakMayBeLongerOnlyWhenTheWindowIsFullAndItReachesTheOldestKnownResult() {
        assertTrue(calculate(results("W".repeat(100))).currentStreak().atLeast());
        assertFalse(calculate(results("W".repeat(99))).currentStreak().atLeast());
        assertFalse(calculate(results("W".repeat(99) + "L")).currentStreak().atLeast());
        assertEquals(new Streak(WIN, 98, true, true), calculate(results("W".repeat(98) + "??")).currentStreak());
    }

    @Test
    void windowIsFullBasedOnTheRawRowCount() {
        var rows = results("W".repeat(99));
        rows.add(rows.getFirst());

        var result = calculate(rows);

        assertEquals(99, result.windowMatches());
        assertEquals(new Streak(WIN, 99, true, true), result.currentStreak());
    }

    @Test
    void heroStreakEndsAtEachMatchAndIgnoresOtherHeroes() {
        var result = calculate(List.of(
                win(6).heroId(AXE).build(),
                loss(5).heroId(LINA).build(),
                win(4).heroId(AXE).build(),
                loss(3).heroId(AXE).build(),
                loss(2).heroId(LINA).build()));

        assertEquals(List.of(
                new Streak(WIN, 2, false, true),
                new Streak(LOSS, 2, false, true),
                new Streak(WIN, 1, false, false),
                new Streak(LOSS, 1, false, false),
                new Streak(LOSS, 1, false, false)), result.matches().stream().map(PlayerMatch::heroStreak).toList());
        assertEquals(new Streak(WIN, 2, false, true), result.favoriteHeroes().getFirst().currentStreak());
    }

    @Test
    void heroStreakAtLeastDependsOnThatHerosOldestMatch() {
        var rows = results("L".repeat(98));
        rows.addFirst(win(1_000).startTime(1_000L).heroId(LINA).build());
        rows.add(win(500).startTime(0L).heroId(AXE).build());

        var matches = calculate(rows).matches();

        assertEquals(new Streak(WIN, 1, true, false), matches.getFirst().heroStreak());
        assertEquals(new Streak(LOSS, 98, false, true), matches.get(1).heroStreak());
    }

    @Test
    void matchLimitShortensOnlyTheMatchList() {
        var rows = results("WWWWWWL");

        var limited = calculate(rows, null, 2);
        var all = calculate(rows, null, 100);

        assertEquals(2, limited.matches().size());
        assertEquals(6, limited.matches().getFirst().heroStreak().count());
        assertEquals(all.matches().subList(0, 2), limited.matches());
        assertEquals(all.windowMatches(), limited.windowMatches());
        assertEquals(all.recentForm(), limited.recentForm());
        assertEquals(all.favoriteHeroes(), limited.favoriteHeroes());
        assertEquals(all.records(), limited.records());
        assertEquals(all.averages(), limited.averages());
    }

    @Test
    void matchWithoutHeroCountsForThePlayerButNotForHeroes() {
        var result = calculate(List.of(
                win(3).heroId(0L).build(), win(2).heroId(null).build(), win(1).heroId(AXE).build()));

        assertEquals(3, result.currentStreak().count());
        assertNull(result.matches().get(0).hero());
        assertNull(result.matches().get(0).heroStreak());
        assertNull(result.matches().get(1).hero());
        assertNull(result.matches().get(1).heroStreak());
        assertEquals(1, result.favoriteHeroes().size());
        assertEquals(AXE, result.favoriteHeroes().getFirst().hero().id());
        assertNull(result.records().longestWinStreak().match().hero());
    }

    @Test
    void unknownHeroKeepsItsIdAndIsStillCounted() {
        var result = calculate(List.of(win(2).heroId(999L).build(), win(1).heroId(AXE).build()));

        assertEquals(new HeroSummary(999L, null, null), result.matches().getFirst().hero());
        assertEquals(new HeroSummary(AXE, "Axe", "/axe.png"), result.matches().get(1).hero());
        assertTrue(result.favoriteHeroes().stream().anyMatch(stat -> stat.hero().id() == 999L && stat.games() == 1));
    }

    @Test
    void kdaTreatsZeroDeathsAsOneAndNeedsAllThreeValues() {
        var result = calculate(List.of(
                win(3).kills(4).deaths(0).assists(5).build(),
                win(2).kills(5).deaths(3).assists(5).build(),
                win(1).kills(50).deaths(null).assists(5).build()));

        assertEquals(9.0, result.matches().get(0).kda());
        assertEquals(3.33, result.matches().get(1).kda());
        assertNull(result.matches().get(2).kda());
        // (9 + 10) / 3: summed totals, not the mean of the two match values.
        assertEquals(6.33, result.averages().kda());
        assertEquals(6.33, result.favoriteHeroes().getFirst().kda());
    }

    @Test
    void recentFormUsesTheNewestTwentyKnownResults() {
        var form = calculate(results("?" + "L".repeat(9) + "W".repeat(11) + "L".repeat(10)),
                calculator.lifetime(3739, 2954), 20).recentForm();

        assertEquals(20, form.games());
        assertEquals(11, form.wins());
        assertEquals(9, form.losses());
        assertEquals(0.55, form.winRate());
        assertEquals(-0.0086, form.winRateDelta());
        assertEquals(20, form.results().size());
        assertEquals(LOSS, form.results().getFirst());
    }

    @Test
    void winRateDeltaUsesUnroundedRates() {
        // 1/3 - 1/6 = 0.1667, while subtracting the rounded rates would give 0.1666.
        var form = calculate(results("WLL"), calculator.lifetime(1, 5), 20).recentForm();

        assertEquals(0.3333, form.winRate());
        assertEquals(0.1667, form.winRateDelta());
    }

    @Test
    void winRateDeltaNeedsLifetimeGames() {
        assertNull(calculate(results("W"), null, 20).recentForm().winRateDelta());
        assertNull(calculate(results("W"), calculator.lifetime(0, 0), 20).recentForm().winRateDelta());
        assertEquals(new Lifetime(3739, 2954, 0.5586), calculator.lifetime(3739, 2954));
        assertNull(calculator.lifetime(0, 0).winRate());
    }

    @Test
    void favoriteHeroesAreOrderedByGamesWinsRecencyAndId() {
        var rows = new ArrayList<OpenDotaPlayerMatchCandidate>();
        rows.add(loss(20).heroId(10L).build());
        rows.add(loss(19).heroId(10L).build());
        rows.add(loss(18).heroId(10L).build());
        rows.add(win(17).heroId(11L).build());
        rows.add(win(16).heroId(11L).build());
        rows.add(loss(15).heroId(12L).build());
        rows.add(win(14).heroId(12L).build());
        rows.add(win(13).heroId(13L).build());
        rows.add(loss(12).heroId(13L).build());
        rows.add(win(11).heroId(15L).startTime(5L).build());
        rows.add(win(10).heroId(14L).startTime(5L).build());

        assertEquals(List.of(10L, 11L, 12L, 13L, 14L), heroIds(calculate(rows).favoriteHeroes()));
    }

    @Test
    void bestHeroesNeedFiveGamesAndMoreWinsThanLosses() {
        var rows = new ArrayList<OpenDotaPlayerMatchCandidate>();
        addGames(rows, 1L, 4, 0);
        addGames(rows, 2L, 3, 3);
        addGames(rows, 3L, 3, 2);

        var result = calculate(rows);

        assertEquals(List.of(3L), heroIds(result.bestHeroes()));
        assertEquals(5, result.bestHeroesMinGames());
        var best = result.bestHeroes().getFirst();
        assertEquals(5, best.games());
        assertEquals(3, best.wins());
        assertEquals(2, best.losses());
        assertEquals(0.6, best.winRate());
        assertTrue(heroIds(result.favoriteHeroes()).contains(3L));
    }

    @Test
    void bestHeroesAreRankedByWilsonLowerBoundInsteadOfWinRate() {
        var rows = new ArrayList<OpenDotaPlayerMatchCandidate>();
        addGames(rows, 1L, 4, 1);
        addGames(rows, 2L, 22, 7);

        assertEquals(List.of(2L, 1L), heroIds(calculate(rows).bestHeroes()));
    }

    @Test
    void bestHeroTiesAreBrokenByKdaThenId() {
        var rows = new ArrayList<OpenDotaPlayerMatchCandidate>();
        addGames(rows, 4L, 5, 0);
        addGames(rows, 3L, 5, 0);
        for (int i = 0; i < 5; i++) {
            rows.add(win(500 + i).heroId(9L).kills(9).deaths(1).assists(9).build());
            rows.add(win(600 + i).heroId(1L).kills(null).build());
        }

        assertEquals(List.of(9L, 3L, 4L, 1L), heroIds(calculate(rows).bestHeroes()));
    }

    @Test
    void heroListsHaveAtMostFiveHeroes() {
        var rows = new ArrayList<OpenDotaPlayerMatchCandidate>();
        for (long hero = 1; hero <= 7; hero++) addGames(rows, hero, 5, 0);

        var result = calculate(rows);

        assertEquals(5, result.bestHeroes().size());
        assertEquals(5, result.favoriteHeroes().size());
    }

    @Test
    void longestWinStreakLinksToItsNewestMatchAndTheNewestStreakWinsTies() {
        var record = calculate(results("LWWLWWL")).records().longestWinStreak();

        assertEquals(2, record.value());
        assertEquals(6L, record.match().matchId());
        assertFalse(record.atLeast());
    }

    @Test
    void longestWinStreakReachingTheEndOfAFullWindowMayBeLonger() {
        assertTrue(calculate(results("L".repeat(90) + "W".repeat(10))).records().longestWinStreak().atLeast());
        assertFalse(calculate(results("W".repeat(90) + "L".repeat(10))).records().longestWinStreak().atLeast());
        assertNull(calculate(results("LL")).records().longestWinStreak());
    }

    @Test
    void newestMatchWinsRecordTiesAndUnknownResultsCount() {
        var records = calculate(List.of(
                match(3).radiantWin(null).kills(10).deaths(2).assists(0).duration(3_000).build(),
                win(2).kills(10).deaths(5).assists(0).duration(3_000).build(),
                win(1).kills(3).deaths(9).assists(0).duration(2_000).build())).records();

        assertEquals(10, records.mostKills().value());
        assertEquals(3L, records.mostKills().match().matchId());
        assertNull(records.mostKills().match().result());
        assertEquals(3_000, records.longestMatch().value());
        assertEquals(3L, records.longestMatch().match().matchId());
        assertEquals(5.0, records.bestKda().value());
        assertFalse(records.mostKills().atLeast());
    }

    @Test
    void bestKdaTiePrefersMoreKillsAndAssistsThenTheNewest() {
        var records = calculate(List.of(
                win(3).kills(5).deaths(1).assists(0).build(),
                win(2).kills(5).deaths(2).assists(5).build(),
                win(1).kills(5).deaths(2).assists(5).build())).records();

        assertEquals(5.0, records.bestKda().value());
        assertEquals(2L, records.bestKda().match().matchId());
    }

    @Test
    void mostKillsIsNullWithoutKills() {
        assertNull(calculate(List.of(win(1).kills(0).build())).records().mostKills());
    }

    @Test
    void averagesIgnoreMissingValuesAndIncludeUnknownResults() {
        var averages = calculate(List.of(
                match(3).radiantWin(null).kills(1).lastHits(100).duration(1_000).build(),
                win(2).kills(2).lastHits(null).duration(1_001).build(),
                win(1).kills(2).lastHits(101).duration(null).build())).averages();

        assertEquals(1.7, averages.kills());
        assertEquals(100.5, averages.lastHits());
        assertEquals(1_001L, averages.durationSeconds());
        assertNull(averages.goldPerMinute());
    }

    @Test
    void turboIsNamedAndUnknownGameModesFallBack() {
        var matches = calculate(List.of(
                win(3).gameMode(23).build(), win(2).gameMode(999).build(), win(1).gameMode(null).build())).matches();

        assertEquals(List.of(GameMode.TURBO, GameMode.UNKNOWN, GameMode.UNKNOWN),
                matches.stream().map(PlayerMatch::gameMode).toList());
    }

    @Test
    void emptyHistoryHasEmptyListsAndNoStats() {
        var result = calculate(List.of());

        assertEquals(0, result.windowMatches());
        assertNull(result.currentStreak());
        assertNull(result.recentForm());
        assertEquals(List.of(), result.matches());
        assertEquals(List.of(), result.bestHeroes());
        assertEquals(List.of(), result.favoriteHeroes());
        assertEquals(new Records(null, null, null, null), result.records());
        assertEquals(new Averages(null, null, null, null, null, null, null, null), result.averages());
    }

    @Test
    void rowsWithoutAMatchIdAreIgnored() {
        var rows = new ArrayList<OpenDotaPlayerMatchCandidate>(Collections.singletonList(null));
        rows.add(win(1).matchId(null).build());
        rows.add(win(1).build());

        assertEquals(1, calculate(rows).windowMatches());
        assertNotNull(calculate(rows).currentStreak());
    }

    private PlayerOverview calculate(List<OpenDotaPlayerMatchCandidate> rows) {
        return calculate(rows, null, 100);
    }

    private PlayerOverview calculate(List<OpenDotaPlayerMatchCandidate> rows, Lifetime lifetime, int matchLimit) {
        var axe = Hero.builder().id(AXE).localizedName("Axe").image("/axe.png").build();
        return calculator.calculate(null, lifetime, rows, Map.of(AXE, axe), matchLimit);
    }

    /** One Axe match per letter, newest first: W, L or ? for an unknown result. The oldest match has ID 1. */
    private List<OpenDotaPlayerMatchCandidate> results(String results) {
        var rows = new ArrayList<OpenDotaPlayerMatchCandidate>();
        for (int i = 0; i < results.length(); i++) {
            long id = results.length() - i;
            rows.add(switch (results.charAt(i)) {
                case 'W' -> win(id).build();
                case 'L' -> loss(id).build();
                default -> match(id).build();
            });
        }
        return rows;
    }

    private void addGames(List<OpenDotaPlayerMatchCandidate> rows, long heroId, int wins, int losses) {
        for (int i = 0; i < wins; i++) rows.add(win(rows.size() + 1).heroId(heroId).build());
        for (int i = 0; i < losses; i++) rows.add(loss(rows.size() + 1).heroId(heroId).build());
    }

    private List<Long> heroIds(List<HeroStat> stats) {
        return stats.stream().map(stat -> stat.hero().id()).toList();
    }

    private OpenDotaPlayerMatchCandidateBuilder win(long id) {
        return match(id).radiantWin(true);
    }

    private OpenDotaPlayerMatchCandidateBuilder loss(long id) {
        return match(id).radiantWin(false);
    }

    private OpenDotaPlayerMatchCandidateBuilder match(long id) {
        return OpenDotaPlayerMatchCandidate.builder()
                .matchId(id).startTime(id).playerSlot(0).heroId(AXE)
                .kills(1).deaths(1).assists(1).duration(1_800);
    }
}
