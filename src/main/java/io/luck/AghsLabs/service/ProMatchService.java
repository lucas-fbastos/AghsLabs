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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Stores which professional players won a match, and with which hero. */
@Service
public class ProMatchService {

    private static final int PRACTICE_LOBBY = 1;

    private final ProMatchRepository proMatchRepository;
    private final ProMatchPlayerRepository proMatchPlayerRepository;
    private final ProPlayerRepository proPlayerRepository;
    private final HeroRepository heroRepository;

    public ProMatchService(ProMatchRepository proMatchRepository,
                           ProMatchPlayerRepository proMatchPlayerRepository,
                           ProPlayerRepository proPlayerRepository,
                           HeroRepository heroRepository) {
        this.proMatchRepository = proMatchRepository;
        this.proMatchPlayerRepository = proMatchPlayerRepository;
        this.proPlayerRepository = proPlayerRepository;
        this.heroRepository = heroRepository;
    }

    public boolean isStored(Long matchId) {
        return proMatchRepository.existsById(matchId);
    }

    /**
     * Stores the match with every known professional player of the winning team.
     *
     * @return whether the match was stored
     */
    @Transactional
    public boolean save(OpenDotaPlayerMatchDetails match) {
        if (!isUsable(match) || isStored(match.matchId())) return false;

        List<OpenDotaMatchPlayer> winners = match.players().stream()
                .filter(player -> player.accountId() != null && player.heroId() != null)
                .filter(player -> player.getTeam().won(match.radiantWin()))
                .toList();
        Set<Long> proIds = proPlayerRepository
                .findAllById(winners.stream().map(OpenDotaMatchPlayer::accountId).toList()).stream()
                .map(ProPlayer::getAccountId)
                .collect(Collectors.toSet());
        // A hero released after the hero table was filled cannot be referenced yet.
        Set<Long> heroIds = heroRepository
                .findAllById(winners.stream().map(OpenDotaMatchPlayer::heroId).toList()).stream()
                .map(Hero::getId)
                .collect(Collectors.toSet());

        List<ProMatchPlayer> entries = winners.stream()
                .filter(player -> proIds.contains(player.accountId()) && heroIds.contains(player.heroId()))
                .map(player -> new ProMatchPlayer(match.matchId(), player.accountId(), player.heroId(),
                        validPosition(player.positionEst())))
                .toList();
        if (entries.isEmpty()) return false;

        proMatchRepository.saveAndFlush(ProMatch.builder()
                .matchId(match.matchId())
                .matchDate(Instant.ofEpochSecond(match.startTime()))
                .build());
        proMatchPlayerRepository.saveAll(entries);
        return true;
    }

    private static boolean isUsable(OpenDotaPlayerMatchDetails match) {
        return match != null && match.isParsed()
                && match.matchId() != null && match.startTime() != null
                && match.radiantWin() != null && match.players() != null
                && !isPractice(match);
    }

    /** Tournament matches are often played in practice lobbies; only the league tells them apart. */
    private static boolean isPractice(OpenDotaPlayerMatchDetails match) {
        return Integer.valueOf(PRACTICE_LOBBY).equals(match.lobbyType())
                && (match.leagueId() == null || match.leagueId() <= 0);
    }

    private static Integer validPosition(Integer position) {
        return position != null && position >= 1 && position <= 5 ? position : null;
    }
}
