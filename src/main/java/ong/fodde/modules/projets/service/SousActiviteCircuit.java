package ong.fodde.modules.projets.service;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.circuits.dto.CircuitDtos.LigneAValider;
import ong.fodde.modules.circuits.entity.TypeCircuit;
import ong.fodde.modules.circuits.service.DecisionCircuit;

/** Circuit des sous-activités branché sur le moteur (07/12/2026). */
@Component
public class SousActiviteCircuit implements DecisionCircuit {

    private final SousActiviteService service;

    public SousActiviteCircuit(SousActiviteService service) {
        this.service = service;
    }

    @Override
    public TypeCircuit type() {
        return TypeCircuit.SOUS_ACTIVITE;
    }

    @Override
    public void valider(UUID demandeId, User user) {
        service.valider(demandeId, user);
    }

    @Override
    public void renvoyer(UUID demandeId, String motif, User user) {
        service.renvoyer(demandeId, motif, user);
    }

    @Override
    public Optional<LigneAValider> ligne(UUID demandeId) {
        return service.ligneAValider(demandeId);
    }
}
