-- Décision FODDE du 09/12/2026 : un justificatif ne se valide pas.
-- Le justificatif d'une avance est imputé dès son dépôt ; le circuit JUSTIFICATIF est désactivé.
-- Les justificatifs encore en attente sont imputés, leurs étapes ouvertes sont annulées.

CREATE SCHEMA IF NOT EXISTS sauvegarde_20261209;
DROP TABLE IF EXISTS sauvegarde_20261209.justif_circuit_validation, sauvegarde_20261209.justif_etape_demande,
  sauvegarde_20261209.justif_justifications_avance, sauvegarde_20261209.justif_avances;
CREATE TABLE sauvegarde_20261209.justif_circuit_validation AS SELECT * FROM circuit_validation;
CREATE TABLE sauvegarde_20261209.justif_etape_demande AS SELECT * FROM etape_demande;
CREATE TABLE sauvegarde_20261209.justif_justifications_avance AS SELECT * FROM justifications_avance;
CREATE TABLE sauvegarde_20261209.justif_avances AS SELECT * FROM avances;

UPDATE circuit_validation SET actif = false WHERE type_demande = 'JUSTIFICATIF';

-- Imputation des justificatifs en attente sur leur avance.
WITH attente AS (
  SELECT avance_id, sum(montant) AS montant, max(date_justification) AS date_j
  FROM justifications_avance WHERE statut = 'EN_ATTENTE' AND NOT is_deleted GROUP BY avance_id
)
UPDATE avances a
SET montant_justifie = coalesce(a.montant_justifie, 0) + t.montant,
    date_justification = t.date_j,
    statut = CASE WHEN coalesce(a.montant_justifie, 0) + t.montant >= a.montant THEN 'SOLDEE' ELSE 'PARTIELLEMENT_JUSTIFIEE' END::statut_avance
FROM attente t WHERE a.id = t.avance_id;

UPDATE justifications_avance
SET statut = 'VALIDEE', valide_par = soumis_par, date_validation = now()
WHERE statut = 'EN_ATTENTE' AND NOT is_deleted;

UPDATE etape_demande
SET statut = 'ANNULEE', motif = 'Un justificatif ne se valide pas : imputé au dépôt', decide_le = now()
WHERE type_demande = 'JUSTIFICATIF' AND statut = 'EN_ATTENTE';

-- Contrôle
SELECT (SELECT count(*) FROM etape_demande WHERE type_demande = 'JUSTIFICATIF' AND statut = 'EN_ATTENTE') AS etapes_ouvertes,
       (SELECT count(*) FROM justifications_avance WHERE statut = 'EN_ATTENTE') AS justificatifs_en_attente,
       (SELECT count(*) FROM circuit_validation WHERE type_demande = 'JUSTIFICATIF' AND actif) AS circuits_actifs;
