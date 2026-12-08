package ong.fodde.modules.financier.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import ong.fodde.modules.financier.entity.JustificationAvance;

public interface JustificationAvanceRepository extends JpaRepository<JustificationAvance, UUID> {

    List<JustificationAvance> findByAvanceIdAndIsDeletedFalseOrderByCreatedAtAsc(UUID avanceId);
}
