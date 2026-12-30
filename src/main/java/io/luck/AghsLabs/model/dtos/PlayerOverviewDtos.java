package io.luck.AghsLabs.model.dtos;

import io.luck.AghsLabs.model.Enums.GameMode;
import lombok.Builder;

import java.util.List;

public final class PlayerOverviewDtos {
    private PlayerOverviewDtos() {}

    @Builder
    public record PlayerOverview(
            OverviewPlayer player,
            Lifetime lifetime,
            int windowMatches,
            Streak currentStreak,
            RecentForm recentForm,
            List<PlayerMatch> matches,
            int bestHeroesMinGames,
            List<HeroStat> bestHeroes,
            List<HeroStat> favoriteHeroes,
            Records records,
            Averages averages
    ) {}

    @Builder
    public record OverviewPlayer(
            Long accountId,
            String personaName,
            String name,
            String avatarFull,
            String profileUrl,
            String countryCode,
            Integer rankTier,
            Integer leaderboardRank,
            boolean pro,
            String teamName,
            String teamTag
    ) {}

    @Builder
    public record Lifetime(
            long wins,
            long losses,
            Double winRate
    ) {}

    public enum MatchResult {
        WIN,
        LOSS
    }

    /** {@code atLeast}: the streak may have started before the oldest loaded match. */
    @Builder
    public record Streak(
            MatchResult type,
            int count,
            boolean atLeast,
            boolean highlight
    ) {}

    @Builder
    public record RecentForm(
            int games,
            int wins,
            int losses,
            double winRate,
            Double winRateDelta,
            List<MatchResult> results
    ) {}

    @Builder
    public record HeroSummary(
            Long id,
            String localizedName,
            String image
    ) {}

    @Builder
    public record PlayerMatch(
            Long matchId,
            Integer playerSlot,
            HeroSummary hero,
            MatchResult result,
            GameMode gameMode,
            Long startTime,
            Integer durationSeconds,
            Integer kills,
            Integer deaths,
            Integer assists,
            Double kda,
            Integer goldPerMinute,
            Integer xpPerMinute,
            Integer lastHits,
            Streak heroStreak
    ) {}

    @Builder
    public record HeroStat(
            HeroSummary hero,
            int games,
            int wins,
            int losses,
            double winRate,
            Double kda,
            Streak currentStreak
    ) {}

    @Builder
    public record Records(
            RecordEntry longestWinStreak,
            RecordEntry mostKills,
            RecordEntry bestKda,
            RecordEntry longestMatch
    ) {}

    @Builder
    public record RecordEntry(
            Number value,
            boolean atLeast,
            RecordMatch match
    ) {}

    @Builder
    public record RecordMatch(
            Long matchId,
            HeroSummary hero,
            MatchResult result,
            Long startTime,
            Integer kills,
            Integer deaths,
            Integer assists
    ) {}

    @Builder
    public record Averages(
            Double kills,
            Double deaths,
            Double assists,
            Double kda,
            Double goldPerMinute,
            Double xpPerMinute,
            Double lastHits,
            Long durationSeconds
    ) {}
}
