package ong.fodde.modules.projets.entity;

/**
 * Statut d'un programme, géré par le système : brouillon (non soumis), en validation (soumis),
 * en cours (validé par le Directeur exécutif), clôturé (date de fin passée).
 */
public enum StatutProgramme {
    BROUILLON,
    EN_VALIDATION,
    EN_COURS,
    CLOTURE
}
