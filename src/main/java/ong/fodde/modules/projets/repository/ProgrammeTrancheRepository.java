package ong.fodde.modules.projets.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import ong.fodde.modules.projets.entity.ProgrammeTranche;

@Repository
public interface ProgrammeTrancheRepository extends JpaRepository<ProgrammeTranche, UUID> {

    List<ProgrammeTranche> findByProgrammeId(UUID programmeId);
}
