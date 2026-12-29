package io.luck.AghsLabs.repository;

import io.luck.AghsLabs.model.entity.ProMatchPlayer;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ProMatchPlayerRepository extends JpaRepository<ProMatchPlayer, ProMatchPlayer.Key> {

    @Query("""
            SELECT entry
            FROM ProMatchPlayer entry
            JOIN FETCH entry.proMatch played
            JOIN FETCH entry.proPlayer
            JOIN FETCH entry.hero
            WHERE entry.position = :position
            ORDER BY played.matchDate DESC, played.matchId DESC
            """)
    List<ProMatchPlayer> findNewestByPosition(@Param("position") Integer position, Pageable pageable);

    @Query("""
            SELECT entry
            FROM ProMatchPlayer entry
            JOIN FETCH entry.proMatch played
            JOIN FETCH entry.proPlayer
            JOIN FETCH entry.hero
            WHERE entry.heroId = :heroId
            ORDER BY played.matchDate DESC, played.matchId DESC
            """)
    List<ProMatchPlayer> findNewestByHero(@Param("heroId") Long heroId, Pageable pageable);
}
