package io.luck.AghsLabs.service;

import io.luck.AghsLabs.model.Enums.Faction;
import io.luck.AghsLabs.model.Match;
import io.luck.AghsLabs.model.MatchPlayer;
import io.luck.AghsLabs.model.dtos.MatchInsights;
import io.luck.AghsLabs.model.dtos.MatchInsights.*;
import io.luck.AghsLabs.model.entity.Item;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.function.ToDoubleFunction;
import java.util.function.ToLongFunction;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Team totals, best-in-match marks, MVPs and repeated items of one match. Does no I/O. */
@Component
public class MatchInsightsCalculator {

    private static final int MVP_COUNT = 3;

    private static final Comparator<MatchPlayer> KILLS_FIRST = Comparator
            .comparingLong((MatchPlayer player) -> orZero(player.kills())).reversed()
            .thenComparing(MatchPlayer::playerSlot, Comparator.nullsLast(Comparator.naturalOrder()));

    public MatchInsights calculate(Match match) {
        List<MatchPlayer> radiant = byKills(match.getRadiantTeam());
        List<MatchPlayer> dire = byKills(match.getDireTeam());
        List<MatchPlayer> players = Stream.concat(radiant.stream(), dire.stream()).toList();
        // Without a slot, a player still counts in totals but nothing can point to them.
        List<MatchPlayer> identified = players.stream().filter(player -> player.playerSlot() != null).toList();

        Faction winner = match.getRadiantWin() == null ? null
                : match.getRadiantWin() ? Faction.RADIANT : Faction.DIRE;
        TeamInsight radiantTeam = team(Faction.RADIANT, match.getRadiantName(), match.getRadiantScore(), winner, radiant);
        TeamInsight direTeam = team(Faction.DIRE, match.getDireName(), match.getDireScore(), winner, dire);

        return MatchInsights.builder()
                .winner(winner)
                .teams(winner == Faction.DIRE ? List.of(direTeam, radiantTeam) : List.of(radiantTeam, direTeam))
                .highlights(highlights(identified))
                .bars(bars(identified))
                .coreMvps(top(identified, MatchInsightsCalculator::coreScore))
                .supportMvps(top(identified, MatchInsightsCalculator::supportScore))
                .repeatedItems(repeatedItems(players))
                .build();
    }

    private static List<MatchPlayer> byKills(Collection<MatchPlayer> team) {
        return team == null ? List.of() : team.stream().sorted(KILLS_FIRST).toList();
    }

    private static TeamInsight team(Faction side, String name, Integer score, Faction winner, List<MatchPlayer> players) {
        return TeamInsight.builder()
                .side(side)
                .name(name)
                .winner(side == winner)
                .score(score)
                .totals(new Totals(
                        sum(players, player -> orZero(player.kills())),
                        sum(players, player -> orZero(player.deaths())),
                        sum(players, player -> orZero(player.assists())),
                        sum(players, player -> orZero(player.heroDamage())),
                        sum(players, MatchInsightsCalculator::netWorth)))
                .playerSlots(slots(players))
                .build();
    }

    private static List<Highlight> highlights(List<MatchPlayer> players) {
        return Stream.of(
                        highlight(HighlightType.MOST_KILLS, players, player -> orZero(player.kills())),
                        highlight(HighlightType.MOST_DAMAGE, players, player -> orZero(player.heroDamage())),
                        highlight(HighlightType.TOP_HEALER, players, player -> orZero(player.heroHeal())),
                        highlight(HighlightType.TOP_TANK, players, MatchInsightsCalculator::damageTaken),
                        highlight(HighlightType.RICHEST, players, MatchInsightsCalculator::netWorth))
                .flatMap(Optional::stream)
                .toList();
    }

    /** Empty when nobody has data for it, which is common in matches that were not parsed. */
    private static Optional<Highlight> highlight(HighlightType type, List<MatchPlayer> players,
                                                 ToLongFunction<MatchPlayer> value) {
        long best = max(players, value);
        if (best <= 0) return Optional.empty();
        return Optional.of(new Highlight(type, best,
                slots(players.stream().filter(player -> value.applyAsLong(player) == best).toList())));
    }

    private static List<PlayerBars> bars(List<MatchPlayer> players) {
        long kills = max(players, player -> orZero(player.kills()));
        long heroDamage = max(players, player -> orZero(player.heroDamage()));
        long netWorth = max(players, MatchInsightsCalculator::netWorth);
        return players.stream()
                .map(player -> new PlayerBars(player.playerSlot(),
                        share(orZero(player.kills()), kills),
                        share(orZero(player.heroDamage()), heroDamage),
                        share(netWorth(player), netWorth)))
                .toList();
    }

    private static List<Integer> top(List<MatchPlayer> players, ToDoubleFunction<MatchPlayer> score) {
        return slots(players.stream()
                .sorted(Comparator.comparingDouble(score).reversed())
                .limit(MVP_COUNT)
                .toList());
    }

    private static double coreScore(MatchPlayer player) {
        return orZero(player.kills()) * 3
                + orZero(player.assists()) * 0.5
                + orZero(player.heroDamage()) / 7000.0
                + netWorth(player) / 10000.0
                - orZero(player.deaths()) * 1.2;
    }

    private static double supportScore(MatchPlayer player) {
        return orZero(player.heroHeal()) / 3000.0
                + (player.stuns() == null ? 0 : player.stuns()) / 2
                + orZero(player.obsPlaced()) * 2
                + orZero(player.senPlaced()) * 2;
    }

    private static List<RepeatedItem> repeatedItems(List<MatchPlayer> players) {
        Map<Long, List<Item>> copiesById = players.stream()
                .filter(player -> player.items() != null)
                .flatMap(player -> player.items().stream())
                .filter(item -> item != null && item.getItemId() != null)
                .collect(Collectors.groupingBy(Item::getItemId));
        return copiesById.values().stream()
                .filter(copies -> copies.size() > 1)
                .map(copies -> new RepeatedItem(copies.getFirst().getItemId(), copies.getFirst().getName(),
                        copies.getFirst().getImage(), copies.size()))
                .sorted(Comparator.comparingInt(RepeatedItem::count).reversed()
                        .thenComparing(RepeatedItem::name, Comparator.nullsFirst(String.CASE_INSENSITIVE_ORDER))
                        .thenComparing(RepeatedItem::itemId))
                .toList();
    }

    private static long netWorth(MatchPlayer player) {
        return player.netWorth() != null ? player.netWorth() : orZero(player.gold()) + orZero(player.goldSpent());
    }

    private static long damageTaken(MatchPlayer player) {
        return player.damageTaken() == null ? 0
                : player.damageTaken().values().stream().filter(Objects::nonNull).mapToLong(Long::longValue).sum();
    }

    private static List<Integer> slots(List<MatchPlayer> players) {
        return players.stream().map(MatchPlayer::playerSlot).filter(Objects::nonNull).toList();
    }

    private static long sum(List<MatchPlayer> players, ToLongFunction<MatchPlayer> value) {
        return players.stream().mapToLong(value).sum();
    }

    private static long max(List<MatchPlayer> players, ToLongFunction<MatchPlayer> value) {
        return players.stream().mapToLong(value).max().orElse(0);
    }

    private static double share(long value, long best) {
        return best <= 0 ? 0
                : BigDecimal.valueOf((double) value / best).setScale(4, RoundingMode.HALF_UP).doubleValue();
    }

    private static long orZero(Number value) {
        return value == null ? 0 : value.longValue();
    }
}
