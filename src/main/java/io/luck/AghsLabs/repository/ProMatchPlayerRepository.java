package io.luck.AghsLabs.repository;

import io.luck.AghsLabs.model.entity.ProMatchPlayer;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface ProMatchPlayerRepository extends JpaRepository<ProMatchPlayer, ProMatchPlayer.Key> {

    @Query("""
            SELECT entry
            FROM ProMatchPlayer entry
            JOIN FETCH entry.proMatch played
            JOIN FETCH entry.proPlayer
            JOIN FETCH entry.hero
            WHERE entry.position = :position
            ORDER BY played.matchDate DESC, played.matchId DESC, entry.id.proPlayerId DESC
            """)
    List<ProMatchPlayer> findNewestByPosition(@Param("position") Integer position, Pageable pageable);

    @Query("""
            SELECT entry
            FROM ProMatchPlayer entry
            JOIN FETCH entry.proMatch played
            JOIN FETCH entry.proPlayer
            JOIN FETCH entry.hero
            WHERE entry.heroId = :heroId
            ORDER BY played.matchDate DESC, played.matchId DESC, entry.id.proPlayerId DESC
            """)
    List<ProMatchPlayer> findNewestByHero(@Param("heroId") Long heroId, Pageable pageable);

    /**
     * Newest first, after the given win, or from the start when {@code lastMatchId} is 0. A position, hero or
     * player of 0 stands for any.
     */
    @Query("""
            SELECT entry
            FROM ProMatchPlayer entry
            JOIN FETCH entry.proMatch played
            JOIN FETCH entry.proPlayer
            JOIN FETCH entry.hero
            WHERE (:position = 0 OR entry.position = :position)
              AND (:heroId = 0 OR entry.heroId = :heroId)
              AND (:proPlayerId = 0 OR entry.id.proPlayerId = :proPlayerId)
              AND (:lastMatchId = 0
                   OR played.matchId = :lastMatchId AND entry.id.proPlayerId < :lastPlayerId
                   OR played.matchDate = (SELECT last.matchDate FROM ProMatch last WHERE last.matchId = :lastMatchId)
                      AND played.matchId < :lastMatchId
                   OR played.matchDate < (SELECT last.matchDate FROM ProMatch last WHERE last.matchId = :lastMatchId))
            ORDER BY played.matchDate DESC, played.matchId DESC, entry.id.proPlayerId DESC
            """)
    List<ProMatchPlayer> findPage(@Param("position") int position, @Param("heroId") long heroId,
                                  @Param("proPlayerId") long proPlayerId, @Param("lastMatchId") long lastMatchId,
                                  @Param("lastPlayerId") long lastPlayerId, Pageable pageable);

    /** Newest first. A position or hero of 0 stands for any. */
    @Query("""
            SELECT entry
            FROM ProMatchPlayer entry
            JOIN FETCH entry.proMatch played
            JOIN FETCH entry.proPlayer
            JOIN FETCH entry.hero
            WHERE played.matchId IN :matchIds
              AND entry.id.proPlayerId = :proPlayerId
              AND (:position = 0 OR entry.position = :position)
              AND (:heroId = 0 OR entry.heroId = :heroId)
            ORDER BY played.matchDate DESC, played.matchId DESC
            """)
    List<ProMatchPlayer> findByMatches(@Param("matchIds") Collection<Long> matchIds, @Param("position") int position,
                                       @Param("heroId") long heroId, @Param("proPlayerId") long proPlayerId);
}
