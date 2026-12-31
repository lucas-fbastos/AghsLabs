package io.luck.AghsLabs.repository;

import io.luck.AghsLabs.model.entity.ItemAbility;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ItemAbilityRepository extends JpaRepository<ItemAbility,Long> {
}
