package io.luck.AghsLabs.model.mapper;

import io.luck.AghsLabs.model.dtos.PlayerOverviewDtos.OverviewPlayer;
import io.luck.AghsLabs.model.dtos.PlayerSearchResult;
import io.luck.AghsLabs.model.entity.Player;
import io.luck.AghsLabs.model.entity.ProPlayer;
import io.luck.AghsLabs.providers.opendota.model.OpenDotaPlayer;

public final class PlayerMapper {

    private PlayerMapper() {}

    public static Player toPlayer(OpenDotaPlayer openDotaPlayer){
        return Player.builder()
                .accountId(openDotaPlayer.profile().accountId())
                .rankTier(openDotaPlayer.rankTier())
                .leaderboardRank(openDotaPlayer.leaderboardRank())
                .mmrEstimate(openDotaPlayer.computedMmr())
                .avatarImage(openDotaPlayer.profile().avatar())
                .avatarImageMedium(openDotaPlayer.profile().avatarMedium())
                .avatarImageFull(openDotaPlayer.profile().avatarFull())
                .lastLogin(openDotaPlayer.profile().lastLogin())
                .cheese(openDotaPlayer.profile().cheese())
                .name(openDotaPlayer.profile().name())
                .personaName(openDotaPlayer.profile().personaName())
                .plus(Boolean.TRUE.equals(openDotaPlayer.profile().plus()))
                .steamId(openDotaPlayer.profile().steamId())
                .profileURL(openDotaPlayer.profile().profileUrl())
                .locCountryCode(openDotaPlayer.profile().locCountryCode())
                .contributor(openDotaPlayer.profile().isContributor())
                .subscriber(openDotaPlayer.profile().isSubscriber())
                .build();
    }

    public static OverviewPlayer toOverviewPlayer(ProPlayer pro) {
        return toOverviewPlayer(pro.getAccountId(), pro, pro);
    }

    /** @param pro the stored professional player with the same account, or null */
    public static OverviewPlayer toOverviewPlayer(Long accountId, Player player, ProPlayer pro) {
        return OverviewPlayer.builder()
                .accountId(accountId)
                .personaName(player.getPersonaName())
                .name(player.getName())
                .avatarFull(player.getAvatarImageFull())
                .profileUrl(player.getProfileURL())
                .countryCode(player.getLocCountryCode())
                .rankTier(player.getRankTier())
                .leaderboardRank(player.getLeaderboardRank())
                .pro(pro != null)
                .teamName(pro == null ? null : pro.getTeamName())
                .teamTag(pro == null ? null : pro.getTeamTag())
                .build();
    }

    public static PlayerSearchResult toSearchResult(ProPlayer pro) {
        return PlayerSearchResult.builder()
                .accountId(pro.getAccountId())
                .personaName(pro.getPersonaName())
                .avatarFull(pro.getAvatarImageFull())
                .lastMatchTime(pro.getLastLogin())
                .pro(true)
                .teamName(pro.getTeamName())
                .teamTag(pro.getTeamTag())
                .build();
    }
}
