package ong.fodde.modules.projets.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import ong.fodde.modules.projets.entity.ProgrammeAvancement;

@Repository
public interface ProgrammeAvancementRepository extends JpaRepository<ProgrammeAvancement, UUID> {

    List<ProgrammeAvancement> findByProgrammeId(UUID programmeId);
}
