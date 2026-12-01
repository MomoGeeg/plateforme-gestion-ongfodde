-- Équipe de projet affectée par la RH : fiches employés, avec ou sans compte.
-- Un seul chargé de projet par projet ; un employé peut être affecté à plusieurs projets.

CREATE TABLE IF NOT EXISTS equipe_projet_employes (
    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    projet_id   uuid NOT NULL REFERENCES projets (id),
    employe_id  uuid NOT NULL REFERENCES employes (id),
    fonction    varchar(30) NOT NULL DEFAULT 'MEMBRE',
    created_at  timestamp NOT NULL DEFAULT now(),
    updated_at  timestamp,
    is_deleted  boolean NOT NULL DEFAULT false,
    CONSTRAINT equipe_projet_employes_fonction_ck CHECK (fonction IN ('CHARGE_PROJET', 'MEMBRE')),
    CONSTRAINT equipe_projet_employes_unique UNIQUE (projet_id, employe_id)
);

CREATE UNIQUE INDEX IF NOT EXISTS equipe_projet_employes_un_charge_idx
    ON equipe_projet_employes (projet_id) WHERE fonction = 'CHARGE_PROJET';
