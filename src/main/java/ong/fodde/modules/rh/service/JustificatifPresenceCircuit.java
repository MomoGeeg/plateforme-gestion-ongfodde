package ong.fodde.modules.rh.service;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.circuits.dto.CircuitDtos.LigneAValider;
import ong.fodde.modules.circuits.entity.TypeCircuit;
import ong.fodde.modules.circuits.service.DecisionCircuit;

/** Circuit des justificatifs de présence branché sur le moteur. Un justificatif ne se renvoie pas : il se refuse. */
@Component
public class JustificatifPresenceCircuit implements DecisionCircuit {

    private final JustificatifsPresenceService service;

    public JustificatifPresenceCircuit(JustificatifsPresenceService service) {
        this.service = service;
    }

    @Override
    public TypeCircuit type() {
        return TypeCircuit.PRESENCE;
    }

    @Override
    public void valider(UUID demandeId, User user) {
        service.valider(demandeId, user);
    }

    @Override
    public void renvoyer(UUID demandeId, String motif, User user) {
        service.refuser(demandeId, user, motif);
    }

    @Override
    public Optional<LigneAValider> ligne(UUID demandeId) {
        return service.ligne(demandeId);
    }
}
