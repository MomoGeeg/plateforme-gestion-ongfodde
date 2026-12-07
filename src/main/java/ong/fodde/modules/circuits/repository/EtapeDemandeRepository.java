package ong.fodde.modules.circuits.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import ong.fodde.modules.circuits.entity.EtapeDemande;
import ong.fodde.modules.circuits.entity.StatutEtape;
import ong.fodde.modules.circuits.entity.TypeCircuit;

public interface EtapeDemandeRepository extends JpaRepository<EtapeDemande, UUID> {

    List<EtapeDemande> findByTypeDemandeAndDemandeId(TypeCircuit typeDemande, UUID demandeId);

    List<EtapeDemande> findByStatutAndRoleValideurIn(StatutEtape statut, Collection<String> roles);
}
