package io.luck.AghsLabs.model.mapper;

import io.luck.AghsLabs.model.Match;
import io.luck.AghsLabs.model.MatchPlayer;
import io.luck.AghsLabs.model.dtos.MatchInsights.TeamInsight;
import io.luck.AghsLabs.model.dtos.MatchOverview;
import io.luck.AghsLabs.model.dtos.PlayerOverviewDtos.HeroSummary;

import java.util.Map;

public final class MatchOverviewMapper {

    private MatchOverviewMapper() {}

    /** The match must have its insights. */
    public static MatchOverview convert(Match match) {
        return MatchOverview.builder()
                .matchId(match.getMatchId())
                .startTime(match.getStartTime())
                .durationSeconds(match.getDuration() == null ? null : match.getDuration().toSeconds())
                .gameMode(match.getGameMode())
                .leagueName(match.getLeague() == null ? null : match.getLeague().name())
                .teams(match.getInsights().teams().stream().map(team -> toTeam(match, team)).toList())
                .build();
    }

    private static MatchOverview.Team toTeam(Match match, TeamInsight team) {
        return MatchOverview.Team.builder()
                .side(team.side())
                .name(team.name())
                .winner(team.winner())
                .score(team.score())
                .players(team.playerSlots().stream()
                        .flatMap(slot -> match.getPlayers().stream().filter(player -> slot.equals(player.playerSlot())))
                        .map(player -> new MatchOverview.Player(player.accountId(), hero(player)))
                        .filter(player -> player.hero() != null)
                        .toList())
                .build();
    }

    private static HeroSummary hero(MatchPlayer player) {
        return player.hero() != null ? HeroMapper.toSummary(player.hero())
                : HeroMapper.toSummary(player.heroId(), Map.of());
    }
}
