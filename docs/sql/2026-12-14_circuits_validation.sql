-- Circuits de validation paramétrables (07/12/2026).
-- circuit_validation : le circuit de chaque type de demande, modifiable sans recoder.
-- etape_demande      : les étapes de chaque demande, copiées du circuit à la soumission.
-- Toutes les règles sont « à confirmer avec FODDE » (a_confirmer = true).
-- Pas de seuil pour l'instant : double validation systématique (seuil_montant vide, non lu).
-- Retour arrière : 2026-12-14_circuits_validation_retour.sql

BEGIN;

CREATE TABLE IF NOT EXISTS circuit_validation (
  id             uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  type_demande   varchar(30)  NOT NULL,
  phase          varchar(30)  NOT NULL DEFAULT 'DEMANDE',
  ordre          int          NOT NULL,
  role_valideur  varchar(50)  NOT NULL REFERENCES roles(nom),
  libelle        varchar(100) NOT NULL,
  role_demandeur varchar(50)  REFERENCES roles(nom),
  repli          boolean      NOT NULL DEFAULT false,
  seuil_montant  numeric(15,2),
  actif          boolean      NOT NULL DEFAULT true,
  a_confirmer    boolean      NOT NULL DEFAULT true,
  modifie_par    uuid REFERENCES users(id),
  created_at     timestamp    NOT NULL DEFAULT now(),
  updated_at     timestamp,
  is_deleted     boolean      NOT NULL DEFAULT false,
  CONSTRAINT circuit_validation_type_chk CHECK (type_demande IN
    ('SOUS_ACTIVITE','MISSION','ACHAT','CONGE','REAMENAGEMENT','APPEL_DE_FONDS','JUSTIFICATIF','DEPENSE','PROGRAMME','TOUS')),
  CONSTRAINT circuit_validation_ordre_chk CHECK (ordre >= 1),
  CONSTRAINT circuit_validation_unique UNIQUE (type_demande, phase, ordre, role_valideur, role_demandeur)
);

CREATE TABLE IF NOT EXISTS etape_demande (
  id             uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  type_demande   varchar(30)  NOT NULL,
  demande_id     uuid         NOT NULL,
  demandeur_id   uuid REFERENCES users(id),
  phase          varchar(30)  NOT NULL,
  ordre          int          NOT NULL,
  role_valideur  varchar(50)  NOT NULL,
  libelle        varchar(100) NOT NULL,
  statut         varchar(20)  NOT NULL DEFAULT 'EN_ATTENTE',
  motif          varchar(500),
  decide_par     uuid REFERENCES users(id),
  decide_le      timestamp,
  created_at     timestamp    NOT NULL DEFAULT now(),
  updated_at     timestamp,
  is_deleted     boolean      NOT NULL DEFAULT false,
  CONSTRAINT etape_demande_statut_chk CHECK (statut IN ('EN_ATTENTE','VALIDEE','REJETEE','RENVOYEE','SAUTEE','ANNULEE'))
);
CREATE INDEX IF NOT EXISTS etape_demande_demande_idx ON etape_demande (type_demande, demande_id);
CREATE INDEX IF NOT EXISTS etape_demande_attente_idx ON etape_demande (statut, role_valideur);

-- Valeurs par défaut (seulement si la table est vide : ne réécrit jamais un circuit modifié).
INSERT INTO circuit_validation (type_demande, phase, ordre, role_valideur, libelle, role_demandeur, repli)
SELECT v.* FROM (VALUES
  ('SOUS_ACTIVITE',  'DEMANDE',      1, 'ROLE_RESPONSABLE_PROGRAMMES', 'Validation du responsable des programmes', NULL, false),
  ('SOUS_ACTIVITE',  'DEMANDE',      2, 'ROLE_RAF',                    'Validation du RAF', NULL, false),
  ('MISSION',        'DEMANDE',      1, 'ROLE_RAF',                    'Validation du RAF', NULL, false),
  ('MISSION',        'DEMANDE',      2, 'ROLE_SE',                     'Validation du Directeur exécutif', NULL, false),
  ('DEPENSE',        'DEMANDE',      1, 'ROLE_RAF',                    'Vérification du RAF', NULL, false),
  ('DEPENSE',        'DEMANDE',      2, 'ROLE_SE',                     'Validation du Directeur exécutif', NULL, false),
  ('ACHAT',          'DEMANDE',      1, 'ROLE_RESPONSABLE_PROGRAMMES', 'Validation du responsable des programmes', NULL, false),
  ('ACHAT',          'DEMANDE',      1, 'ROLE_RAF',                    'Validation du RAF', NULL, false),
  ('ACHAT',          'BON_COMMANDE', 1, 'ROLE_RAF',                    'Vérification du bon de commande par le RAF', NULL, false),
  ('ACHAT',          'BON_COMMANDE', 2, 'ROLE_SE',                     'Vérification du bon de commande par le Directeur exécutif', NULL, false),
  ('REAMENAGEMENT',  'DEMANDE',      1, 'ROLE_RAF',                    'Validation du RAF', NULL, false),
  ('REAMENAGEMENT',  'DEMANDE',      2, 'ROLE_SE',                     'Validation du Directeur exécutif', NULL, false),
  ('CONGE',          'DEMANDE',      1, 'ROLE_RAF',                    'Approbation du RAF', NULL, false),
  ('PROGRAMME',      'DEMANDE',      1, 'ROLE_RAF',                    'Validation du RAF', NULL, false),
  ('PROGRAMME',      'DEMANDE',      1, 'ROLE_SE',                     'Validation du Directeur exécutif', NULL, false),
  ('APPEL_DE_FONDS', 'DEMANDE',      1, 'ROLE_RAF',                    'Validation du RAF', NULL, false),
  ('APPEL_DE_FONDS', 'DEMANDE',      2, 'ROLE_RESPONSABLE_PROGRAMMES', 'Validation du responsable des programmes', NULL, false),
  ('JUSTIFICATIF',   'DEMANDE',      1, 'ROLE_RAF',                    'Validation du RAF', NULL, false),
  -- Repli quand toutes les étapes d'une demande sont sautées (personne ne valide sa propre demande).
  ('TOUS',           'DEMANDE',      1, 'ROLE_SE',                     'Validation du Directeur exécutif', NULL, true),
  ('TOUS',           'DEMANDE',      1, 'ROLE_RAF',                    'Contrôle financier (budget et pièces)', 'ROLE_SE', true)
) AS v(type_demande, phase, ordre, role_valideur, libelle, role_demandeur, repli)
WHERE NOT EXISTS (SELECT 1 FROM circuit_validation);

-- ── Reprise des demandes en cours (rejouable : recalcule à partir des statuts actuels) ──
-- Le demandeur d'une sous-activité n'est pas enregistré (created_by vide) : demandeur_id reste
-- vide et aucune étape n'est sautée, la demande garde exactement son étape actuelle.

DELETE FROM etape_demande e
USING activites a
WHERE e.type_demande = 'SOUS_ACTIVITE' AND e.demande_id = a.id
  AND a.parent_id IS NOT NULL AND a.statut_validation IN ('SOUMISE', 'VALIDEE_RP');

INSERT INTO etape_demande (type_demande, demande_id, demandeur_id, phase, ordre, role_valideur, libelle, statut, decide_par, decide_le)
SELECT 'SOUS_ACTIVITE', a.id, a.created_by, 'DEMANDE', 1, 'ROLE_RESPONSABLE_PROGRAMMES',
       'Validation du responsable des programmes',
       CASE WHEN a.statut_validation = 'VALIDEE_RP' THEN 'VALIDEE' ELSE 'EN_ATTENTE' END,
       a.valide_rp_par, a.date_valide_rp
FROM activites a
WHERE a.parent_id IS NOT NULL AND a.statut_validation IN ('SOUMISE', 'VALIDEE_RP')
UNION ALL
SELECT 'SOUS_ACTIVITE', a.id, a.created_by, 'DEMANDE', 2, 'ROLE_RAF', 'Validation du RAF', 'EN_ATTENTE', NULL, NULL
FROM activites a
WHERE a.parent_id IS NOT NULL AND a.statut_validation IN ('SOUMISE', 'VALIDEE_RP');

DELETE FROM etape_demande e
USING depenses d
WHERE e.type_demande = 'DEPENSE' AND e.demande_id = d.id AND d.statut IN ('SOUMISE', 'VERIFIEE', 'EN_APPROBATION_SE');

INSERT INTO etape_demande (type_demande, demande_id, demandeur_id, phase, ordre, role_valideur, libelle, statut, decide_par)
SELECT 'DEPENSE', d.id, d.saisie_par, 'DEMANDE', 1, 'ROLE_RAF', 'Vérification du RAF',
       CASE WHEN d.statut = 'SOUMISE' THEN 'EN_ATTENTE' ELSE 'VALIDEE' END,
       CASE WHEN d.statut = 'SOUMISE' THEN NULL ELSE d.verifie_par END
FROM depenses d WHERE d.statut IN ('SOUMISE', 'VERIFIEE', 'EN_APPROBATION_SE')
UNION ALL
SELECT 'DEPENSE', d.id, d.saisie_par, 'DEMANDE', 2, 'ROLE_SE', 'Validation du Directeur exécutif', 'EN_ATTENTE', NULL
FROM depenses d WHERE d.statut IN ('SOUMISE', 'VERIFIEE', 'EN_APPROBATION_SE');

-- Contrôle : chaque demande reprise a exactement une étape courante.
SELECT type_demande, count(DISTINCT demande_id) AS demandes, count(*) FILTER (WHERE statut = 'EN_ATTENTE') AS etapes_ouvertes
FROM etape_demande GROUP BY type_demande;

COMMIT;
