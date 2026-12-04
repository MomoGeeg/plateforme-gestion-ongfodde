package ong.fodde.modules.projets.entity;

/**
 * Circuit d'une sous-activité : l'agent la soumet, le RP la valide et la transmet à la RAF,
 * la RAF la valide. Un renvoi (avec motif) la remet à l'agent.
 */
public enum StatutValidationActivite {
    PLANIFIEE,
    SOUMISE,
    VALIDEE_RP,
    VALIDEE_RAF,
    RENVOYEE
}
