package ong.fodde.modules.financier.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import ong.fodde.modules.financier.entity.PieceJustification;

public interface PieceJustificationRepository extends JpaRepository<PieceJustification, UUID> {

    List<PieceJustification> findByJustificationIdAndIsDeletedFalseOrderByCreatedAtAsc(UUID justificationId);
}
