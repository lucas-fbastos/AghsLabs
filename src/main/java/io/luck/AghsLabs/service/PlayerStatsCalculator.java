package io.luck.AghsLabs.service;

import io.luck.AghsLabs.model.Enums.GameMode;
import io.luck.AghsLabs.model.dtos.PlayerOverviewDtos.*;
import io.luck.AghsLabs.model.entity.Hero;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerMatchCandidate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalDouble;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/** Streaks, form, hero stats, records and averages over a player's latest matches. Does no I/O. */
@Component
public class PlayerStatsCalculator {

    public static final int WINDOW_SIZE = 100;
    static final int BEST_HEROES_MIN_GAMES = 5;
    private static final int HERO_LIST_SIZE = 5;
    private static final int RECENT_FORM_GAMES = 20;
    private static final int MIN_HIGHLIGHTED_STREAK = 2;
    private static final double WILSON_Z = 1.96;

    private static final Comparator<OpenDotaPlayerMatchCandidate> NEWEST_FIRST = Comparator
            .comparing(OpenDotaPlayerMatchCandidate::startTime, Comparator.nullsLast(Comparator.reverseOrder()))
            .thenComparing(OpenDotaPlayerMatchCandidate::matchId, Comparator.reverseOrder());

    private static final Comparator<HeroTotals> FAVORITES_FIRST = Comparator
            .comparingInt(HeroTotals::games).reversed()
            .thenComparing(HeroTotals::wins, Comparator.reverseOrder())
            .thenComparing(HeroTotals::lastPlayed, Comparator.nullsLast(Comparator.reverseOrder()))
            .thenComparing(HeroTotals::heroId);

    private static final Comparator<HeroTotals> BEST_FIRST = Comparator
            .comparingDouble(HeroTotals::wilsonLowerBound).reversed()
            .thenComparing(HeroTotals::games, Comparator.reverseOrder())
            .thenComparing(HeroTotals::kda, Comparator.nullsLast(Comparator.reverseOrder()))
            .thenComparing(HeroTotals::heroId);

    /** @param rows the untouched provider response: its size tells whether older matches may exist */
    public PlayerOverview calculate(OverviewPlayer player, Lifetime lifetime,
                                    List<OpenDotaPlayerMatchCandidate> rows,
                                    Map<Long, Hero> heroesById, int matchLimit) {
        boolean full = rows.size() >= WINDOW_SIZE;
        List<OpenDotaPlayerMatchCandidate> matches = newestFirstUnique(rows);
        List<OpenDotaPlayerMatchCandidate> decided = matches.stream()
                .filter(match -> match.playerWon() != null)
                .toList();
        List<Streak> streaks = streaks(decided, full);

        Map<Long, Streak> heroStreaksByMatchId = new HashMap<>();
        List<HeroTotals> heroes = decided.stream()
                .filter(match -> hasHero(match.heroId()))
                .collect(Collectors.groupingBy(OpenDotaPlayerMatchCandidate::heroId))
                .entrySet().stream()
                .map(entry -> {
                    List<OpenDotaPlayerMatchCandidate> heroMatches = entry.getValue();
                    List<Streak> heroStreaks = streaks(heroMatches, full);
                    for (int i = 0; i < heroMatches.size(); i++) {
                        heroStreaksByMatchId.put(heroMatches.get(i).matchId(), heroStreaks.get(i));
                    }
                    return new HeroTotals(entry.getKey(), heroMatches.size(), wins(heroMatches),
                            totalKda(heroMatches), heroMatches.getFirst().startTime(), heroStreaks.getFirst());
                })
                .toList();

        return PlayerOverview.builder()
                .player(player)
                .lifetime(lifetime)
                .windowMatches(matches.size())
                .currentStreak(streaks.isEmpty() ? null : streaks.getFirst())
                .recentForm(recentForm(decided, lifetime))
                .matches(matches.stream()
                        .limit(matchLimit)
                        .map(match -> toPlayerMatch(match, heroesById, heroStreaksByMatchId.get(match.matchId())))
                        .toList())
                .bestHeroesMinGames(BEST_HEROES_MIN_GAMES)
                .bestHeroes(heroes.stream()
                        .filter(hero -> hero.games() >= BEST_HEROES_MIN_GAMES && hero.wins() > hero.losses())
                        .sorted(BEST_FIRST)
                        .limit(HERO_LIST_SIZE)
                        .map(hero -> toHeroStat(hero, heroesById))
                        .toList())
                .favoriteHeroes(heroes.stream()
                        .sorted(FAVORITES_FIRST)
                        .limit(HERO_LIST_SIZE)
                        .map(hero -> toHeroStat(hero, heroesById))
                        .toList())
                .records(records(matches, decided, streaks, heroesById))
                .averages(averages(matches))
                .build();
    }

    public Lifetime lifetime(long wins, long losses) {
        Double winRate = wins + losses == 0 ? null : round(winRate(wins, losses), 4);
        return new Lifetime(wins, losses, winRate);
    }

    /** OpenDota uses hero 0 when no hero was picked. */
    static boolean hasHero(Long heroId) {
        return heroId != null && heroId > 0;
    }

    private List<OpenDotaPlayerMatchCandidate> newestFirstUnique(List<OpenDotaPlayerMatchCandidate> rows) {
        Map<Long, OpenDotaPlayerMatchCandidate> unique = new LinkedHashMap<>();
        rows.stream()
                .filter(match -> match != null && match.matchId() != null)
                .forEach(match -> unique.putIfAbsent(match.matchId(), match));
        return unique.values().stream().sorted(NEWEST_FIRST).toList();
    }

    /** For each match, the streak that ends with it. Expects known results, newest first. */
    private List<Streak> streaks(List<OpenDotaPlayerMatchCandidate> decided, boolean full) {
        Streak[] streaks = new Streak[decided.size()];
        Streak previous = null;
        for (int i = decided.size() - 1; i >= 0; i--) {
            MatchResult type = result(decided.get(i));
            int count = previous != null && previous.type() == type ? previous.count() + 1 : 1;
            boolean reachesOldest = count == decided.size() - i;
            previous = new Streak(type, count, full && reachesOldest, count >= MIN_HIGHLIGHTED_STREAK);
            streaks[i] = previous;
        }
        return Arrays.asList(streaks);
    }

    private RecentForm recentForm(List<OpenDotaPlayerMatchCandidate> decided, Lifetime lifetime) {
        if (decided.isEmpty()) return null;
        List<OpenDotaPlayerMatchCandidate> recent = decided.stream().limit(RECENT_FORM_GAMES).toList();
        int wins = wins(recent);
        int losses = recent.size() - wins;
        double winRate = winRate(wins, losses);
        Double delta = lifetime == null || lifetime.winRate() == null ? null
                : round(winRate - winRate(lifetime.wins(), lifetime.losses()), 4);
        return RecentForm.builder()
                .games(recent.size())
                .wins(wins)
                .losses(losses)
                .winRate(round(winRate, 4))
                .winRateDelta(delta)
                .results(recent.stream().map(PlayerStatsCalculator::result).toList())
                .build();
    }

    private Records records(List<OpenDotaPlayerMatchCandidate> matches,
                            List<OpenDotaPlayerMatchCandidate> decided,
                            List<Streak> streaks, Map<Long, Hero> heroesById) {
        return Records.builder()
                .longestWinStreak(longestWinStreak(decided, streaks, heroesById))
                .mostKills(highest(matches,
                        match -> match.kills() != null && match.kills() > 0,
                        Comparator.comparing(OpenDotaPlayerMatchCandidate::kills),
                        OpenDotaPlayerMatchCandidate::kills, heroesById))
                .bestKda(highest(matches,
                        match -> kda(match) != null,
                        Comparator.comparing(PlayerStatsCalculator::kda)
                                .thenComparing(match -> match.kills() + match.assists()),
                        match -> round(kda(match), 2), heroesById))
                .longestMatch(highest(matches,
                        match -> match.duration() != null,
                        Comparator.comparing(OpenDotaPlayerMatchCandidate::duration),
                        OpenDotaPlayerMatchCandidate::duration, heroesById))
                .build();
    }

    private RecordEntry longestWinStreak(List<OpenDotaPlayerMatchCandidate> decided,
                                         List<Streak> streaks, Map<Long, Hero> heroesById) {
        int longest = -1;
        for (int i = 0; i < streaks.size(); i++) {
            if (streaks.get(i).type() == MatchResult.WIN
                    && (longest < 0 || streaks.get(i).count() > streaks.get(longest).count())) {
                longest = i;
            }
        }
        if (longest < 0) return null;
        Streak streak = streaks.get(longest);
        return new RecordEntry(streak.count(), streak.atLeast(), toRecordMatch(decided.get(longest), heroesById));
    }

    /** Expects matches newest first, so that the newest one wins ties. */
    private RecordEntry highest(List<OpenDotaPlayerMatchCandidate> matches,
                                Predicate<OpenDotaPlayerMatchCandidate> eligible,
                                Comparator<OpenDotaPlayerMatchCandidate> order,
                                Function<OpenDotaPlayerMatchCandidate, Number> value,
                                Map<Long, Hero> heroesById) {
        return matches.stream()
                .filter(eligible)
                .reduce((best, match) -> order.compare(match, best) > 0 ? match : best)
                .map(match -> new RecordEntry(value.apply(match), false, toRecordMatch(match, heroesById)))
                .orElse(null);
    }

    private Averages averages(List<OpenDotaPlayerMatchCandidate> matches) {
        Double duration = average(matches, OpenDotaPlayerMatchCandidate::duration, 0);
        return Averages.builder()
                .kills(average(matches, OpenDotaPlayerMatchCandidate::kills, 1))
                .deaths(average(matches, OpenDotaPlayerMatchCandidate::deaths, 1))
                .assists(average(matches, OpenDotaPlayerMatchCandidate::assists, 1))
                .kda(round(totalKda(matches), 2))
                .goldPerMinute(average(matches, OpenDotaPlayerMatchCandidate::goldPerMinute, 1))
                .xpPerMinute(average(matches, OpenDotaPlayerMatchCandidate::xpPerMinute, 1))
                .lastHits(average(matches, OpenDotaPlayerMatchCandidate::lastHits, 1))
                .durationSeconds(duration == null ? null : duration.longValue())
                .build();
    }

    private static Double average(List<OpenDotaPlayerMatchCandidate> matches,
                                  Function<OpenDotaPlayerMatchCandidate, Integer> value, int decimals) {
        OptionalDouble average = matches.stream()
                .map(value)
                .filter(Objects::nonNull)
                .mapToInt(Integer::intValue)
                .average();
        return average.isEmpty() ? null : round(average.getAsDouble(), decimals);
    }

    private PlayerMatch toPlayerMatch(OpenDotaPlayerMatchCandidate match, Map<Long, Hero> heroesById,
                                      Streak heroStreak) {
        return PlayerMatch.builder()
                .matchId(match.matchId())
                .hero(toHeroSummary(match.heroId(), heroesById))
                .result(result(match))
                .gameMode(GameMode.getById(match.gameMode()).orElse(GameMode.UNKNOWN))
                .startTime(match.startTime())
                .durationSeconds(match.duration())
                .kills(match.kills())
                .deaths(match.deaths())
                .assists(match.assists())
                .kda(round(kda(match), 2))
                .goldPerMinute(match.goldPerMinute())
                .xpPerMinute(match.xpPerMinute())
                .lastHits(match.lastHits())
                .heroStreak(heroStreak)
                .build();
    }

    private RecordMatch toRecordMatch(OpenDotaPlayerMatchCandidate match, Map<Long, Hero> heroesById) {
        return RecordMatch.builder()
                .matchId(match.matchId())
                .hero(toHeroSummary(match.heroId(), heroesById))
                .result(result(match))
                .startTime(match.startTime())
                .kills(match.kills())
                .deaths(match.deaths())
                .assists(match.assists())
                .build();
    }

    private HeroStat toHeroStat(HeroTotals totals, Map<Long, Hero> heroesById) {
        return HeroStat.builder()
                .hero(toHeroSummary(totals.heroId(), heroesById))
                .games(totals.games())
                .wins(totals.wins())
                .losses(totals.losses())
                .winRate(round(winRate(totals.wins(), totals.losses()), 4))
                .kda(round(totals.kda(), 2))
                .currentStreak(totals.currentStreak())
                .build();
    }

    private HeroSummary toHeroSummary(Long heroId, Map<Long, Hero> heroesById) {
        if (!hasHero(heroId)) return null;
        Hero hero = heroesById.get(heroId);
        return HeroSummary.builder()
                .id(heroId)
                .localizedName(hero == null ? null : hero.getLocalizedName())
                .image(hero == null ? null : hero.getImage())
                .build();
    }

    private static MatchResult result(OpenDotaPlayerMatchCandidate match) {
        Boolean won = match.playerWon();
        if (won == null) return null;
        return won ? MatchResult.WIN : MatchResult.LOSS;
    }

    private static int wins(List<OpenDotaPlayerMatchCandidate> matches) {
        return (int) matches.stream().filter(match -> Boolean.TRUE.equals(match.playerWon())).count();
    }

    private static double winRate(long wins, long losses) {
        return (double) wins / (wins + losses);
    }

    private static Double kda(OpenDotaPlayerMatchCandidate match) {
        return totalKda(List.of(match));
    }

    /** Matches missing kills, deaths or assists are skipped; null when none is left. */
    private static Double totalKda(List<OpenDotaPlayerMatchCandidate> matches) {
        boolean found = false;
        long takedowns = 0;
        long deaths = 0;
        for (OpenDotaPlayerMatchCandidate match : matches) {
            if (match.kills() == null || match.deaths() == null || match.assists() == null) continue;
            found = true;
            takedowns += match.kills() + match.assists();
            deaths += match.deaths();
        }
        return found ? (double) takedowns / Math.max(1, deaths) : null;
    }

    private static Double round(Double value, int decimals) {
        return value == null ? null
                : BigDecimal.valueOf(value).setScale(decimals, RoundingMode.HALF_UP).doubleValue();
    }

    private record HeroTotals(Long heroId, int games, int wins, Double kda, Long lastPlayed, Streak currentStreak) {

        int losses() {
            return games - wins;
        }

        /** Lower end of the 95% interval for the win rate, so that a few lucky games do not rank first. */
        double wilsonLowerBound() {
            double rate = (double) wins / games;
            double z2 = WILSON_Z * WILSON_Z;
            double margin = WILSON_Z * Math.sqrt((rate * (1 - rate) + z2 / (4 * games)) / games);
            return (rate + z2 / (2 * games) - margin) / (1 + z2 / games);
        }
    }
}
