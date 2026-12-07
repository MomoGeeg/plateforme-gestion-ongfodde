package ong.fodde.modules.circuits.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import ong.fodde.modules.circuits.entity.TypeCircuit;

/** Données des circuits de validation renvoyées aux écrans. */
public final class CircuitDtos {

    private CircuitDtos() {
    }

    /** Détail d'une demande, fourni par le service métier de son type. */
    public record LigneAValider(
            String ref,
            String objet,
            String demandeur,
            String projet,
            BigDecimal montant,
            Integer dureeJours,
            LocalDateTime recue) {
    }

    /** Demande qui attend la personne connectée, avec l'étape franchie juste avant. */
    public record DemandeAValiderDetail(
            TypeCircuit type,
            UUID demandeId,
            String etapeAttendue,
            String etapeFranchie,
            boolean branche,
            LigneAValider detail) {
    }

    /** Motif d'un renvoi. */
    public record MotifRequest(String motif) {
    }
}
