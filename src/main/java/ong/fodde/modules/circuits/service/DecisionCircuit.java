package ong.fodde.modules.circuits.service;

import java.util.Optional;
import java.util.UUID;

import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.circuits.dto.CircuitDtos.LigneAValider;
import ong.fodde.modules.circuits.entity.TypeCircuit;

/**
 * Circuit d'un type de demande branché sur le moteur : chaque service métier qui l'implémente
 * décide via CircuitValidationService et met à jour ses propres statuts. Un type sans
 * implémentation n'est pas encore branché (ses demandes ne se décident pas depuis les écrans
 * qui s'appuient sur le moteur).
 */
public interface DecisionCircuit {

    TypeCircuit type();

    /** Valide l'étape qui attend l'utilisateur. */
    void valider(UUID demandeId, User user);

    /** Renvoie la demande à son auteur, motif obligatoire. */
    void renvoyer(UUID demandeId, String motif, User user);

    /** Référence, objet, demandeur, projet, montant ou durée, date de réception. */
    Optional<LigneAValider> ligne(UUID demandeId);

    /**
     * Vrai si cette demande relève de ce branchement. Un type peut couvrir plusieurs objets (ACHAT : la
     * demande d'achat, pas encore branchée, et le bon de commande, branché) : seul le second répond vrai.
     */
    default boolean gere(UUID demandeId) {
        return true;
    }
}
