package ong.fodde.modules.projets.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import ong.fodde.modules.projets.entity.RapportBailleurAnnexe;

@Repository
public interface RapportBailleurAnnexeRepository extends JpaRepository<RapportBailleurAnnexe, UUID> {

    List<RapportBailleurAnnexe> findByRapportIdOrderByCreatedAtAsc(UUID rapportId);
}
