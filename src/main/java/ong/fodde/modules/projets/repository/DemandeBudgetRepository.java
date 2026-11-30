package ong.fodde.modules.projets.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import ong.fodde.modules.projets.entity.DemandeBudget;

public interface DemandeBudgetRepository extends JpaRepository<DemandeBudget, UUID> {

    List<DemandeBudget> findByProjetIdOrderByCreatedAtDesc(UUID projetId);
}
