package io.luck.AghsLabs.repository;

import io.luck.AghsLabs.model.entity.Patch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface PatchRepository extends JpaRepository<Patch,Integer> {

    @Query("SELECT p FROM Patch p WHERE p.id = (SELECT MAX(p2.id) FROM Patch p2)")
    Patch getLatestPatch();

    /** The latest patch and the one before it, in that order. */
    List<Patch> findTop2ByOrderByIdDesc();

}
