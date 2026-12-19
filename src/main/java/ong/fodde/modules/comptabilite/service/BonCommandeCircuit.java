package ong.fodde.modules.comptabilite.service;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.circuits.dto.CircuitDtos.LigneAValider;
import ong.fodde.modules.circuits.entity.TypeCircuit;
import ong.fodde.modules.circuits.service.DecisionCircuit;

/**
 * Circuit ACHAT branché pour les bons de commande (phase BON_COMMANDE : RAF puis Directeur exécutif).
 * Les demandes d'achat du même type ne sont pas concernées (gere renvoie faux).
 */
@Component
public class BonCommandeCircuit implements DecisionCircuit {

    private final AchatService service;

    public BonCommandeCircuit(AchatService service) {
        this.service = service;
    }

    @Override
    public TypeCircuit type() {
        return TypeCircuit.ACHAT;
    }

    @Override
    public boolean gere(UUID demandeId) {
        return service.estBon(demandeId);
    }

    @Override
    public void valider(UUID demandeId, User user) {
        service.validerBon(demandeId, user);
    }

    @Override
    public void renvoyer(UUID demandeId, String motif, User user) {
        service.renvoyerBon(demandeId, motif, user);
    }

    @Override
    public Optional<LigneAValider> ligne(UUID demandeId) {
        return service.ligneBon(demandeId);
    }
}
