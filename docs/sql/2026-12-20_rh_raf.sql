-- Ressources humaines de l'espace RAF : sauvegarde, schéma et reprise.
-- À exécuter AVANT 2026-12-20_rh_raf_demo.sql (le type EXCEPTIONNEL doit être validé avant d'être utilisé).

BEGIN;

-- ── 1. Sauvegarde ──────────────────────────────────────────────────────────
CREATE SCHEMA IF NOT EXISTS sauvegarde_20261209;
CREATE TABLE sauvegarde_20261209.rh_employes               AS SELECT * FROM employes;
CREATE TABLE sauvegarde_20261209.rh_contrats               AS SELECT * FROM contrats;
CREATE TABLE sauvegarde_20261209.rh_demandes_conge         AS SELECT * FROM demandes_conge;
CREATE TABLE sauvegarde_20261209.rh_evaluations            AS SELECT * FROM evaluations;
CREATE TABLE sauvegarde_20261209.rh_equipe_projet_employes AS SELECT * FROM equipe_projet_employes;
CREATE TABLE sauvegarde_20261209.rh_projets                AS SELECT * FROM projets;
CREATE TABLE sauvegarde_20261209.rh_financements           AS SELECT * FROM financements;
CREATE TABLE sauvegarde_20261209.rh_parametres_financiers  AS SELECT * FROM parametres_financiers;
CREATE TABLE sauvegarde_20261209.rh_etape_demande          AS SELECT * FROM etape_demande;

-- ── 2. Projets : nom court facultatif (affichage : nom_court, sinon titre) ──
ALTER TABLE projets ADD COLUMN IF NOT EXISTS nom_court VARCHAR(80);

-- ── 3. Affectations aux projets ────────────────────────────────────────────
ALTER TABLE equipe_projet_employes
  ADD COLUMN IF NOT EXISTS poste_sur_projet VARCHAR(60),
  ADD COLUMN IF NOT EXISTS date_debut DATE,
  ADD COLUMN IF NOT EXISTS date_fin DATE;

-- Reprise des affectations existantes : période du projet, poste d'après la fonction.
UPDATE equipe_projet_employes q
SET date_debut = p.date_debut,
    date_fin = p.date_fin,
    poste_sur_projet = CASE q.fonction WHEN 'CHARGE_PROJET' THEN 'Chargé de projet' ELSE 'Animateur' END
FROM projets p
WHERE p.id = q.projet_id AND q.date_debut IS NULL;

ALTER TABLE equipe_projet_employes
  ALTER COLUMN poste_sur_projet SET NOT NULL,
  ALTER COLUMN date_debut SET NOT NULL,
  ADD CONSTRAINT equipe_projet_employes_dates_ck CHECK (date_fin IS NULL OR date_fin >= date_debut);

-- Un employé peut revenir sur un projet pour une autre période : le contrôle de chevauchement
-- est fait par le serveur.
ALTER TABLE equipe_projet_employes DROP CONSTRAINT IF EXISTS equipe_projet_employes_unique;

-- ── 4. Congés ──────────────────────────────────────────────────────────────
ALTER TYPE type_conge ADD VALUE IF NOT EXISTS 'EXCEPTIONNEL';

CREATE TABLE IF NOT EXISTS jours_feries (
  jour DATE PRIMARY KEY,
  libelle VARCHAR(100) NOT NULL
);
ALTER TABLE jours_feries ENABLE ROW LEVEL SECURITY;

-- Jours fériés du Sénégal. Les fêtes musulmanes suivent la lune : dates estimées, à confirmer
-- chaque année.
INSERT INTO jours_feries (jour, libelle) VALUES
  ('2026-01-01', 'Jour de l''an'),
  ('2026-03-20', 'Korité (date à confirmer)'),
  ('2026-04-04', 'Fête de l''indépendance'),
  ('2026-04-06', 'Lundi de Pâques'),
  ('2026-05-01', 'Fête du travail'),
  ('2026-05-14', 'Ascension'),
  ('2026-05-25', 'Lundi de Pentecôte'),
  ('2026-05-27', 'Tabaski (date à confirmer)'),
  ('2026-06-26', 'Tamkharit (date à confirmer)'),
  ('2026-08-02', 'Grand Magal de Touba (date à confirmer)'),
  ('2026-08-15', 'Assomption'),
  ('2026-08-26', 'Maouloud (date à confirmer)'),
  ('2026-11-01', 'Toussaint'),
  ('2026-12-25', 'Noël'),
  ('2027-01-01', 'Jour de l''an'),
  ('2027-03-10', 'Korité (date à confirmer)'),
  ('2027-03-29', 'Lundi de Pâques'),
  ('2027-04-04', 'Fête de l''indépendance'),
  ('2027-05-01', 'Fête du travail'),
  ('2027-05-06', 'Ascension'),
  ('2027-05-17', 'Lundi de Pentecôte et Tabaski (Tabaski à confirmer)'),
  ('2027-06-15', 'Tamkharit (date à confirmer)'),
  ('2027-07-23', 'Grand Magal de Touba (date à confirmer)'),
  ('2027-08-15', 'Assomption et Maouloud (Maouloud à confirmer)'),
  ('2027-11-01', 'Toussaint'),
  ('2027-12-25', 'Noël')
ON CONFLICT (jour) DO NOTHING;

-- Solde annuel : acquis enregistré ; pris = congés ANNUEL approuvés de l'année ; restant calculé.
CREATE TABLE IF NOT EXISTS soldes_conges (
  employe_id UUID NOT NULL REFERENCES employes(id),
  annee INT NOT NULL,
  acquis NUMERIC(5,1) NOT NULL CHECK (acquis >= 0),
  updated_at TIMESTAMP NOT NULL DEFAULT now(),
  updated_by UUID,
  PRIMARY KEY (employe_id, annee)
);
ALTER TABLE soldes_conges ENABLE ROW LEVEL SECURITY;

-- Reprise : 30 jours acquis en 2026 pour chaque fiche active (valeur par défaut actuelle).
INSERT INTO soldes_conges (employe_id, annee, acquis)
SELECT id, 2026, 30 FROM employes WHERE is_deleted = false AND cast(statut AS text) = 'ACTIF'
ON CONFLICT DO NOTHING;

-- Plafond de report des congés : clé créée vide, règle à confirmer avec FODDE.
INSERT INTO parametres_financiers (cle, valeur, libelle, updated_at)
VALUES ('plafond_report_conges', '', 'Plafond de report des congés en jours (à confirmer)', now())
ON CONFLICT (cle) DO NOTHING;

-- ── 5. Évaluations ─────────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS campagnes_evaluation (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  annee INT NOT NULL UNIQUE,
  date_cloture DATE NOT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT now(),
  created_by UUID
);
ALTER TABLE campagnes_evaluation ENABLE ROW LEVEL SECURITY;

ALTER TABLE evaluations
  ADD COLUMN IF NOT EXISTS campagne_id UUID REFERENCES campagnes_evaluation(id),
  ADD COLUMN IF NOT EXISTS date_prevue DATE,
  ADD COLUMN IF NOT EXISTS etape VARCHAR(20),
  ALTER COLUMN evaluateur_id DROP NOT NULL,
  ADD CONSTRAINT evaluations_etape_ck CHECK (etape IS NULL OR etape IN ('A_PLANIFIER', 'PLANIFIEE', 'REALISEE')),
  ADD CONSTRAINT evaluations_note_ck CHECK (note_globale IS NULL OR note_globale BETWEEN 0 AND 5);

-- EN_RETARD n'est jamais stocké : étape différente de REALISEE et date prévue dépassée.
CREATE UNIQUE INDEX IF NOT EXISTS evaluations_campagne_employe_idx
  ON evaluations (campagne_id, employe_id) WHERE campagne_id IS NOT NULL AND is_deleted = false;

COMMIT;
