package ong.fodde.modules.projets.entity;

/**
 * Statut d'un programme, géré par le système : brouillon (non soumis), en validation (soumis),
 * en cours (validé par le Directeur exécutif), suspendu, clôturé (date de fin passée ou choix du RP).
 */
public enum StatutProgramme {
    BROUILLON,
    EN_VALIDATION,
    EN_COURS,
    SUSPENDU,
    CLOTURE
}
