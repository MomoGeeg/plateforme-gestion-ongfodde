package ong.fodde.modules.comptabilite.service;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.circuits.dto.CircuitDtos.LigneAValider;
import ong.fodde.modules.circuits.entity.TypeCircuit;
import ong.fodde.modules.circuits.service.DecisionCircuit;

/** Circuit des appels de fonds branché sur le moteur (19/12/2026) : RAF puis RP. */
@Component
public class AppelFondsCircuit implements DecisionCircuit {

    private final AppelFondsService service;

    public AppelFondsCircuit(AppelFondsService service) {
        this.service = service;
    }

    @Override
    public TypeCircuit type() {
        return TypeCircuit.APPEL_DE_FONDS;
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
