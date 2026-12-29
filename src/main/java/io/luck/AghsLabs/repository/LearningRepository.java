package io.luck.AghsLabs.repository;

import io.luck.AghsLabs.model.Enums.LearningRole;
import io.luck.AghsLabs.model.entity.Learning;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface LearningRepository extends JpaRepository<Learning, Long> {

    Optional<Learning> findByHeroId(Long heroId);

    Optional<Learning> findByRole(LearningRole role);
}
