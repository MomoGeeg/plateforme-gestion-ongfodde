package ong.fodde.modules.circuits.entity;

/** État d'une étape de validation d'une demande. */
public enum StatutEtape {
    EN_ATTENTE,
    VALIDEE,
    REJETEE,
    /** Renvoyée au demandeur pour correction. */
    RENVOYEE,
    /** Le demandeur a le rôle du valideur : personne ne valide sa propre demande. */
    SAUTEE,
    /** Fermée sans décision (rejet ou renvoi à une autre étape, nouvelle soumission). */
    ANNULEE
}
