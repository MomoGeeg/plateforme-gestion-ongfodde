package ong.fodde.modules.projets.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import ong.fodde.modules.projets.entity.ProgrammeResultat;

@Repository
public interface ProgrammeResultatRepository extends JpaRepository<ProgrammeResultat, UUID> {

    List<ProgrammeResultat> findByProgrammeId(UUID programmeId);
}
