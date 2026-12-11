package ong.fodde.modules.circuits.entity;

/** Types de demandes dont le circuit de validation est paramétré en base (table circuit_validation). */
public enum TypeCircuit {
    SOUS_ACTIVITE,
    MISSION,
    ACHAT,
    CONGE,
    REAMENAGEMENT,
    APPEL_DE_FONDS,
    JUSTIFICATIF,
    DEPENSE,
    PROGRAMME,
    /** Justificatif d'absence ou de retard (Présences). */
    PRESENCE,
    /** Lignes de repli, valables pour tous les types. */
    TOUS
}
