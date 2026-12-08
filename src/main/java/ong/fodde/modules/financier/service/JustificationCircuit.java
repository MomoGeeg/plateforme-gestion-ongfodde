package ong.fodde.modules.financier.service;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.circuits.dto.CircuitDtos.LigneAValider;
import ong.fodde.modules.circuits.entity.TypeCircuit;
import ong.fodde.modules.circuits.service.DecisionCircuit;

/** Circuit des justificatifs d'avance branché sur le moteur (08/12/2026). */
@Component
public class JustificationCircuit implements DecisionCircuit {

    private final JustificationAvanceService service;

    public JustificationCircuit(JustificationAvanceService service) {
        this.service = service;
    }

    @Override
    public TypeCircuit type() {
        return TypeCircuit.JUSTIFICATIF;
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
        return service.ligne(demandeId);
    }
}
