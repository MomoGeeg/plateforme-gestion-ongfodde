package ong.fodde.modules.rh.service;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.circuits.dto.CircuitDtos.LigneAValider;
import ong.fodde.modules.circuits.entity.TypeCircuit;
import ong.fodde.modules.circuits.service.DecisionCircuit;

/** Circuit des congés branché sur le moteur (09/12/2026). Un congé ne se renvoie pas : il se refuse. */
@Component
public class CongeCircuit implements DecisionCircuit {

    private final DemandeCongeService service;

    public CongeCircuit(DemandeCongeService service) {
        this.service = service;
    }

    @Override
    public TypeCircuit type() {
        return TypeCircuit.CONGE;
    }

    @Override
    public void valider(UUID demandeId, User user) {
        service.valider(demandeId, user);
    }

    @Override
    public void renvoyer(UUID demandeId, String motif, User user) {
        service.rejeter(demandeId, user, motif);
    }

    @Override
    public Optional<LigneAValider> ligne(UUID demandeId) {
        return service.ligneAValider(demandeId);
    }
}
