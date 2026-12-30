package io.luck.AghsLabs.model.mapper;

import io.luck.AghsLabs.core.analyzer.MatchStats;
import io.luck.AghsLabs.model.Enums.GameMode;
import io.luck.AghsLabs.model.dtos.PlayerOverviewDtos.MatchResult;
import io.luck.AghsLabs.model.dtos.PlayerOverviewDtos.PlayerMatch;
import io.luck.AghsLabs.model.dtos.PlayerOverviewDtos.Streak;
import io.luck.AghsLabs.model.entity.Hero;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayerMatchCandidate;

import java.util.Map;

public final class PlayerMatchMapper {

    private PlayerMatchMapper() {}

    public static PlayerMatch toPlayerMatch(OpenDotaPlayerMatchCandidate match, Map<Long, Hero> heroesById,
                                            Streak heroStreak) {
        return PlayerMatch.builder()
                .matchId(match.matchId())
                .playerSlot(match.playerSlot())
                .hero(HeroMapper.toSummary(match.heroId(), heroesById))
                .result(toResult(match))
                .gameMode(GameMode.getById(match.gameMode()).orElse(GameMode.UNKNOWN))
                .startTime(match.startTime())
                .durationSeconds(match.duration())
                .kills(match.kills())
                .deaths(match.deaths())
                .assists(match.assists())
                .kda(MatchStats.round(MatchStats.kda(match), 2))
                .goldPerMinute(match.goldPerMinute())
                .xpPerMinute(match.xpPerMinute())
                .lastHits(match.lastHits())
                .heroStreak(heroStreak)
                .build();
    }

    /** Null when the winner is unknown. */
    public static MatchResult toResult(OpenDotaPlayerMatchCandidate match) {
        Boolean won = match.playerWon();
        if (won == null) return null;
        return won ? MatchResult.WIN : MatchResult.LOSS;
    }
}
