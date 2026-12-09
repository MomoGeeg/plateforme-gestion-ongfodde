-- Remet le circuit DEPENSE du moteur en phase avec le statut des dépenses.
-- Avant ce correctif, un changement de statut d'une dépense ne mettait pas le moteur à jour :
-- une dépense rejetée restait comptée dans « À valider », une nouvelle soumission n'y entrait pas.
-- Sauvegarde préalable : sauvegarde_20261209.etape_demande.

CREATE SCHEMA IF NOT EXISTS sauvegarde_20261209;
DROP TABLE IF EXISTS sauvegarde_20261209.etape_demande;
CREATE TABLE sauvegarde_20261209.etape_demande AS SELECT * FROM etape_demande;

-- 1. Dépenses qui n'attendent plus de décision : les étapes ouvertes sont fermées.
UPDATE etape_demande e
SET statut = CASE d.statut WHEN 'REJETEE' THEN 'REJETEE' WHEN 'VALIDEE' THEN 'VALIDEE' ELSE 'ANNULEE' END,
    motif = CASE WHEN d.statut = 'REJETEE' THEN left(d.motif_rejet, 500) ELSE e.motif END,
    decide_le = now()
FROM depenses d
WHERE e.type_demande = 'DEPENSE' AND e.demande_id = d.id AND e.statut = 'EN_ATTENTE'
  AND d.statut NOT IN ('SOUMISE', 'VERIFIEE', 'EN_APPROBATION_SE');

-- 2. Dépenses vérifiées : l'étape du RAF est validée.
UPDATE etape_demande e
SET statut = 'VALIDEE', decide_par = d.verifie_par, decide_le = now()
FROM depenses d
WHERE e.type_demande = 'DEPENSE' AND e.demande_id = d.id AND e.statut = 'EN_ATTENTE'
  AND e.role_valideur = 'ROLE_RAF' AND d.statut IN ('VERIFIEE', 'EN_APPROBATION_SE');

-- 3. Dépenses en attente sans circuit ouvert : circuit par défaut (RAF puis SE).
INSERT INTO etape_demande (type_demande, demande_id, demandeur_id, phase, ordre, role_valideur, libelle, statut, decide_par)
SELECT 'DEPENSE', d.id, d.saisie_par, 'DEMANDE', 1, 'ROLE_RAF', 'Vérification du RAF',
       CASE WHEN d.statut = 'SOUMISE' THEN 'EN_ATTENTE' ELSE 'VALIDEE' END,
       CASE WHEN d.statut = 'SOUMISE' THEN NULL ELSE d.verifie_par END
FROM depenses d
WHERE d.statut IN ('SOUMISE', 'VERIFIEE', 'EN_APPROBATION_SE')
  AND NOT EXISTS (SELECT 1 FROM etape_demande x WHERE x.type_demande = 'DEPENSE' AND x.demande_id = d.id AND x.statut = 'EN_ATTENTE')
UNION ALL
SELECT 'DEPENSE', d.id, d.saisie_par, 'DEMANDE', 2, 'ROLE_SE', 'Validation du Directeur exécutif', 'EN_ATTENTE', NULL
FROM depenses d
WHERE d.statut IN ('SOUMISE', 'VERIFIEE', 'EN_APPROBATION_SE')
  AND NOT EXISTS (SELECT 1 FROM etape_demande x WHERE x.type_demande = 'DEPENSE' AND x.demande_id = d.id AND x.statut = 'EN_ATTENTE');

-- Contrôle : aucune dépense close avec une étape ouverte.
SELECT count(*) AS ecarts
FROM etape_demande e JOIN depenses d ON d.id = e.demande_id
WHERE e.type_demande = 'DEPENSE' AND e.statut = 'EN_ATTENTE'
  AND d.statut NOT IN ('SOUMISE', 'VERIFIEE', 'EN_APPROBATION_SE');
