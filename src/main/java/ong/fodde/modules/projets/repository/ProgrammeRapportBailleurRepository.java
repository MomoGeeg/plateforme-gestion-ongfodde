package ong.fodde.modules.projets.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import ong.fodde.modules.projets.entity.ProgrammeRapportBailleur;

@Repository
public interface ProgrammeRapportBailleurRepository extends JpaRepository<ProgrammeRapportBailleur, UUID> {

    List<ProgrammeRapportBailleur> findByProgrammeId(UUID programmeId);
}
