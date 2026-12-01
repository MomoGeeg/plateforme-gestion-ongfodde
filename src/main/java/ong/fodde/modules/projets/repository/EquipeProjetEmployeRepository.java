package ong.fodde.modules.projets.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import ong.fodde.modules.projets.entity.EquipeProjetEmploye;
import ong.fodde.modules.projets.entity.FonctionEquipe;

public interface EquipeProjetEmployeRepository extends JpaRepository<EquipeProjetEmploye, UUID> {

    List<EquipeProjetEmploye> findByProjetId(UUID projetId);

    Optional<EquipeProjetEmploye> findByProjetIdAndEmployeId(UUID projetId, UUID employeId);

    Optional<EquipeProjetEmploye> findByProjetIdAndFonction(UUID projetId, FonctionEquipe fonction);
}
