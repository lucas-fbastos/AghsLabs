package io.luck.AghsLabs.service;

import io.luck.AghsLabs.model.dtos.LikedMatchDtos.SavedMatch;
import io.luck.AghsLabs.model.entity.LikedMatch;
import io.luck.AghsLabs.repository.LikedMatchRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/** The matches each player saved for later. */
@Service
public class LikedMatchService {

    private final LikedMatchRepository likedMatchRepository;

    public LikedMatchService(LikedMatchRepository likedMatchRepository) {
        this.likedMatchRepository = likedMatchRepository;
    }

    /** Newest first. */
    public List<SavedMatch> getLikedMatches(Long accountId) {
        return likedMatchRepository.findNewestByAccount(accountId).stream()
                .map(LikedMatchService::toSavedMatch)
                .toList();
    }

    /**
     * Saving a match again changes nothing. The match is not looked up, because OpenDota does not know live ones.
     * Not transactional, so a failed insert does not stop the row from being read.
     */
    public SavedMatch add(Long accountId, Long matchId) {
        var key = new LikedMatch.Key(accountId, matchId);
        if (!likedMatchRepository.existsById(key)) {
            try {
                likedMatchRepository.saveAndFlush(new LikedMatch(accountId, matchId, Instant.now()));
            } catch (DataIntegrityViolationException exception) {
                // Another request saved it first. If it failed for another reason, reading it back fails too.
            }
        }
        return toSavedMatch(likedMatchRepository.findById(key).orElseThrow());
    }

    @Transactional
    public void remove(Long accountId, Long matchId) {
        likedMatchRepository.deleteIfPresent(new LikedMatch.Key(accountId, matchId));
    }

    private static SavedMatch toSavedMatch(LikedMatch entry) {
        return new SavedMatch(entry.getId().getMatchId(), entry.getCreatedAt());
    }
}
