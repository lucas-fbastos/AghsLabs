package io.luck.AghsLabs.repository;

import io.luck.AghsLabs.model.entity.UserLearning;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface UserLearningRepository extends JpaRepository<UserLearning, UserLearning.Key> {

    @Query("""
            SELECT entry
            FROM UserLearning entry
            JOIN FETCH entry.learning learning
            LEFT JOIN FETCH learning.hero
            WHERE entry.id.accountId = :accountId
            ORDER BY entry.createdAt DESC, entry.id.learningId DESC
            """)
    List<UserLearning> findNewestByAccount(@Param("accountId") Long accountId);

    @Modifying
    @Query("DELETE FROM UserLearning entry WHERE entry.id = :id")
    void deleteIfPresent(@Param("id") UserLearning.Key id);
}
