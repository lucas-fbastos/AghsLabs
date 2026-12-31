package io.luck.AghsLabs.repository;

import io.luck.AghsLabs.model.entity.LikedMatch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface LikedMatchRepository extends JpaRepository<LikedMatch, LikedMatch.Key> {

    @Query("""
            SELECT entry
            FROM LikedMatch entry
            WHERE entry.id.accountId = :accountId
            ORDER BY entry.createdAt DESC, entry.id.matchId DESC
            """)
    List<LikedMatch> findNewestByAccount(@Param("accountId") Long accountId);

    @Modifying
    @Query("DELETE FROM LikedMatch entry WHERE entry.id = :id")
    void deleteIfPresent(@Param("id") LikedMatch.Key id);
}
