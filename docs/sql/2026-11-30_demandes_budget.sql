-- Modification du budget d'un projet validé : demande du RP, validation du RAF puis du Directeur exécutif.
-- Le budget du projet ne change qu'à la dernière validation.

CREATE TABLE IF NOT EXISTS demandes_budget (
    id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    projet_id           uuid NOT NULL REFERENCES projets (id),
    budget_salaires     numeric(18, 2) NOT NULL DEFAULT 0,
    budget_activites    numeric(18, 2) NOT NULL DEFAULT 0,
    budget_achats       numeric(18, 2) NOT NULL DEFAULT 0,
    budget_carburant    numeric(18, 2) NOT NULL DEFAULT 0,
    statut              varchar(30) NOT NULL DEFAULT 'EN_ATTENTE_RAF',
    motif_rejet         text,
    demande_par_id      uuid,
    valide_raf_par_id   uuid,
    valide_raf_at       timestamp,
    valide_se_par_id    uuid,
    valide_se_at        timestamp,
    created_at          timestamp NOT NULL DEFAULT now(),
    updated_at          timestamp,
    is_deleted          boolean NOT NULL DEFAULT false,
    CONSTRAINT demandes_budget_statut_ck CHECK (statut IN ('EN_ATTENTE_RAF', 'EN_ATTENTE_SE', 'VALIDEE', 'REJETEE'))
);

CREATE INDEX IF NOT EXISTS demandes_budget_projet_idx ON demandes_budget (projet_id);
