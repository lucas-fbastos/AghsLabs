package io.luck.AghsLabs.service;

import io.luck.AghsLabs.model.Enums.Faction;
import io.luck.AghsLabs.model.Match;
import io.luck.AghsLabs.model.MatchPlayer;
import io.luck.AghsLabs.model.dtos.MatchInsights;
import io.luck.AghsLabs.model.dtos.MatchInsights.*;
import io.luck.AghsLabs.model.entity.Item;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class MatchInsightsCalculatorTest {

    private final MatchInsightsCalculator calculator = new MatchInsightsCalculator();

    @Test
    void winnerComesFirstWithTotalsAndPlayersByKills() {
        var match = match(false,
                List.of(player(0).kills(1).deaths(2).assists(3).heroDamage(100L).netWorth(10L).build()),
                List.of(player(128).kills(2).build(), player(129).kills(5).deaths(1).build(), player(130).kills(2).build()));
        match.setDireName("Dire Team");
        match.setDireScore(9);

        var insights = calculator.calculate(match);

        assertEquals(Faction.DIRE, insights.winner());
        var dire = insights.teams().getFirst();
        assertEquals(Faction.DIRE, dire.side());
        assertEquals("Dire Team", dire.name());
        assertEquals(9, dire.score());
        assertTrue(dire.winner());
        assertEquals(List.of(129, 128, 130), dire.playerSlots());
        assertFalse(insights.teams().getLast().winner());
        assertEquals(new Totals(1, 2, 3, 100, 10), insights.teams().getLast().totals());
    }

    @Test
    void unknownResultHasNoWinnerAndListsRadiantFirst() {
        var insights = calculator.calculate(match(null, List.of(player(0).build()), List.of(player(128).build())));

        assertNull(insights.winner());
        assertEquals(List.of(Faction.RADIANT, Faction.DIRE), insights.teams().stream().map(TeamInsight::side).toList());
        assertTrue(insights.teams().stream().noneMatch(TeamInsight::winner));
    }

    @Test
    void highlightsMarkEveryTiedPlayer() {
        var insights = calculator.calculate(match(true,
                List.of(player(0).kills(7).heroDamage(500L).netWorth(900L).build(),
                        player(1).kills(7).heroHeal(40L).damageTaken(Map.of("a", 5L, "b", 6L)).build()),
                List.of(player(128).kills(3).gold(400L).goldSpent(600L).damageTaken(Map.of("a", 10L)).build())));

        assertEquals(List.of(
                new Highlight(HighlightType.MOST_KILLS, 7, List.of(0, 1)),
                new Highlight(HighlightType.MOST_DAMAGE, 500, List.of(0)),
                new Highlight(HighlightType.TOP_HEALER, 40, List.of(1)),
                new Highlight(HighlightType.TOP_TANK, 11, List.of(1)),
                new Highlight(HighlightType.RICHEST, 1000, List.of(128))), insights.highlights());
    }

    @Test
    void matchWithoutStatsHasNoHighlightsAndEmptyBars() {
        var insights = calculator.calculate(match(false, List.of(player(0).build()), List.of(player(128).build())));

        assertEquals(List.of(), insights.highlights());
        assertEquals(List.of(new PlayerBars(0, 0, 0, 0), new PlayerBars(128, 0, 0, 0)), insights.bars());
        assertEquals(List.of(), insights.repeatedItems());
        assertEquals(List.of(0, 128), insights.coreMvps());
    }

    @Test
    void barsCompareEachPlayerWithTheBestInTheMatch() {
        var insights = calculator.calculate(match(true,
                List.of(player(0).kills(9).heroDamage(300L).netWorth(50L).build()),
                List.of(player(128).kills(3).heroDamage(200L).netWorth(100L).build())));

        assertEquals(List.of(new PlayerBars(0, 1, 1, .5), new PlayerBars(128, .3333, .6667, 1)), insights.bars());
    }

    @Test
    void coreMvpsWeighKillsAssistsDamageNetWorthAndDeaths() {
        // Scores: 9.0, 9.5, 9.6 (death penalty applied), 8.0
        var insights = calculator.calculate(match(true,
                List.of(player(0).kills(3).build(), player(1).kills(3).assists(1).build(),
                        player(2).kills(2).heroDamage(21000L).netWorth(18000L).deaths(1).build()),
                List.of(player(128).assists(16).build())));

        assertEquals(List.of(2, 1, 0), insights.coreMvps());
    }

    @Test
    void supportMvpsWeighHealingStunsAndWards() {
        // Scores: 1.0, 5.0, 6.0, 4.0
        var insights = calculator.calculate(match(true,
                List.of(player(0).heroHeal(3000L).build(), player(1).stuns(10.0).build()),
                List.of(player(128).obsPlaced(1).senPlaced(2).build(), player(129).senPlaced(2).build())));

        assertEquals(List.of(128, 1, 129), insights.supportMvps());
    }

    @Test
    void repeatedItemsSkipEmptySlotsAndSortByCountThenName() {
        var insights = calculator.calculate(match(true,
                List.of(player(0).items(Arrays.asList(item(1, "Wand"), null, item(2, "blink"), item(3, "Solo"))).build()),
                List.of(player(128).items(List.of(item(1, "Wand"), item(2, "blink"), item(4, "Arcane"))).build(),
                        player(129).items(List.of(item(1, "Wand"), item(4, "Arcane"))).build())));

        assertEquals(List.of(new RepeatedItem(1L, "Wand", "/1.png", 3), new RepeatedItem(4L, "Arcane", "/4.png", 2),
                new RepeatedItem(2L, "blink", "/2.png", 2)), insights.repeatedItems());
    }

    @Test
    void playersWithoutASlotCountInTotalsOnly() {
        var insights = calculator.calculate(match(true,
                List.of(MatchPlayer.builder().kills(4).build(), player(1).kills(1).build()), List.of()));

        assertEquals(5, insights.teams().getFirst().totals().kills());
        assertEquals(List.of(1), insights.teams().getFirst().playerSlots());
        assertEquals(List.of(new Highlight(HighlightType.MOST_KILLS, 1, List.of(1))), insights.highlights());
    }

    @Test
    void keepsItsJsonShape() {
        MatchInsights insights = calculator.calculate(match(null, List.of(player(0).kills(2).build()), null));
        var mapper = JsonMapper.builder().build();

        assertEquals(mapper.readTree("""
                {"winner":null,
                 "teams":[{"side":"RADIANT","name":null,"winner":false,"score":null,
                    "totals":{"kills":2,"deaths":0,"assists":0,"heroDamage":0,"netWorth":0},"playerSlots":[0]},
                   {"side":"DIRE","name":null,"winner":false,"score":null,
                    "totals":{"kills":0,"deaths":0,"assists":0,"heroDamage":0,"netWorth":0},"playerSlots":[]}],
                 "highlights":[{"type":"MOST_KILLS","value":2,"playerSlots":[0]}],
                 "bars":[{"playerSlot":0,"kills":1.0,"heroDamage":0.0,"netWorth":0.0}],
                 "coreMvps":[0],"supportMvps":[0],"repeatedItems":[]}
                """), mapper.readTree(mapper.writeValueAsString(insights)));
    }

    private static MatchPlayer.MatchPlayerBuilder player(int slot) {
        return MatchPlayer.builder().playerSlot(slot);
    }

    private static Item item(long id, String name) {
        return Item.builder().itemId(id).name(name).image("/" + id + ".png").build();
    }

    private static Match match(Boolean radiantWin, List<MatchPlayer> radiant, List<MatchPlayer> dire) {
        return Match.builder().radiantWin(radiantWin)
                .radiantTeam(new LinkedHashSet<>(radiant))
                .direTeam(dire == null ? null : new LinkedHashSet<>(dire))
                .build();
    }
}
