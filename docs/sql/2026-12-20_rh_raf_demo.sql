-- Données [Démo] des pages Ressources humaines de la RAF (situation au 09/12/2026).
-- Exécuté le 09/12/2026 (après 2026-12-20_rh_raf.sql, exécuté le même jour). Suppression : docs/sql/nettoyage_demo.sql.
-- Identifiants réservés : d0000000-0000-4000-8000-0000000002xx.
--
-- Résultat attendu au 09/12/2026 :
--   41 dossiers, 38 actifs, 3 en congé, 35 en poste, 3 sortis ;
--   2 contrats finissant dans les 30 jours (31/12/2026 déjà en base, 05/01/2027 [Démo]) ;
--   1 contrat dépassé sur une fiche en poste ;
--   2 congés à valider (le plus ancien du 07/12, l'un avec un solde négatif) ;
--   absents du 14 au 20/12 : 3 dont 1 à valider ;
--   campagne 2026 : 38 évaluations, 22 réalisées (moyenne 3,6), 6 en retard, 4 planifiées, 6 à planifier.
-- Salaires [Démo] du plan de trésorerie : décembre inchangé (4,3 M), janvier et février 4,0 M au lieu de 4,3 M.

BEGIN;

CREATE FUNCTION pg_temp.jours_ouvres(d1 DATE, d2 DATE) RETURNS INT LANGUAGE sql AS $$
  SELECT count(*)::int FROM generate_series(d1, d2, interval '1 day') g
  WHERE extract(isodow FROM g) < 6 AND g::date NOT IN (SELECT jour FROM jours_feries)
$$;

-- ── 1. Projets [Démo] ──────────────────────────────────────────────────────
UPDATE projets SET nom_court = 'Innovation déchets des marchés' WHERE id = 'd0000000-0000-4000-8000-000000000001';
UPDATE projets SET nom_court = 'Leadership des femmes'          WHERE id = 'd0000000-0000-4000-8000-000000000002';

INSERT INTO projets (id, code, titre, nom_court, date_debut, date_fin, budget_total, devise, statut, responsable_id, programme_id) VALUES
  ('d0000000-0000-4000-8000-000000000221', 'PROJ-DEMO-003',
   '[Démo] Faciliter la réalisation du droit à l''alimentation dans le département de MYF', 'Droit à l''alimentation MYF',
   '2025-01-01', '2027-12-31', 0, 'XOF', 'ACTIF', '9b2e8eaa-7252-4878-b1dd-b8f43529fb18', 'd0000000-0000-4000-8000-000000000002'),
  ('d0000000-0000-4000-8000-000000000222', 'PROJ-DEMO-004',
   '[Démo] FtF Sénégal Demal Niaamanteeri : agriculture sensible à la nutrition', 'FtF Demal Niaamanteeri',
   '2025-01-01', '2027-12-31', 0, 'XOF', 'ACTIF', '9b2e8eaa-7252-4878-b1dd-b8f43529fb18', 'd0000000-0000-4000-8000-000000000002'),
  ('d0000000-0000-4000-8000-000000000223', 'PROJ-DEMO-005',
   '[Démo] Un village en marche : aviculture à Sinthiang Fodé', 'Un village en marche',
   '2025-01-01', '2027-12-31', 0, 'XOF', 'ACTIF', '9b2e8eaa-7252-4878-b1dd-b8f43529fb18', 'd0000000-0000-4000-8000-000000000002'),
  ('d0000000-0000-4000-8000-000000000224', 'PROJ-DEMO-006',
   '[Démo] Approche commune (Pata, Kéréwane, Niaming)', 'Approche commune Kéréwane, Pata, Niaming',
   '2025-01-01', '2027-12-31', 0, 'XOF', 'ACTIF', '9b2e8eaa-7252-4878-b1dd-b8f43529fb18', 'd0000000-0000-4000-8000-000000000001');

-- Conventions à 0 F, seulement pour afficher le bailleur des nouveaux projets.
INSERT INTO financements (id, bailleur_id, projet_id, reference_convention, montant_accorde, devise, date_debut, date_fin) VALUES
  ('d0000000-0000-4000-8000-000000000225', '804480d2-6aea-49a1-9496-e77c370b9d96', 'd0000000-0000-4000-8000-000000000221',
   '[Démo] Convention AEXCID · Droit à l''alimentation', 0, 'XOF', '2025-01-01', '2027-12-31'),
  ('d0000000-0000-4000-8000-000000000226', 'fb45b923-f835-4a84-bf54-e45bf3e13405', 'd0000000-0000-4000-8000-000000000222',
   '[Démo] Convention USAID · FtF Demal Niaamanteeri', 0, 'XOF', '2025-01-01', '2027-12-31'),
  ('d0000000-0000-4000-8000-000000000227', 'a9eb5130-9337-4ccf-b5d5-6cf8c6ec22ce', 'd0000000-0000-4000-8000-000000000223',
   '[Démo] Convention DATS · Un village en marche', 0, 'XOF', '2025-01-01', '2027-12-31'),
  ('d0000000-0000-4000-8000-000000000228', '8238e5ef-5169-4c56-8c9d-4f2d14dd1300', 'd0000000-0000-4000-8000-000000000224',
   '[Démo] Convention ChildFund · Approche commune', 0, 'XOF', '2025-01-01', '2027-12-31');

-- ── 2. Employés [Démo] : 6 actifs, 3 sortis ────────────────────────────────
INSERT INTO employes (id, matricule, nom, prenom, poste, departement, service, pole, date_embauche, statut, solde_conges) VALUES
  ('d0000000-0000-4000-8000-000000000201', 'EMP-DEMO-03', '[Démo] Agent', 'Animatrice 1', 'Animatrice', 'Programmes', 'Programmes', 'PROGRAMMES', '2025-01-01', 'ACTIF', 0),
  ('d0000000-0000-4000-8000-000000000202', 'EMP-DEMO-04', '[Démo] Agent', 'Animateur 5', 'Animateur', 'Programmes', 'Programmes', 'PROGRAMMES', '2025-03-01', 'ACTIF', 0),
  ('d0000000-0000-4000-8000-000000000203', 'EMP-DEMO-05', '[Démo] Agent', 'Chauffeur 2', 'Chauffeur', 'Logistique', 'Logistique', 'RAF', '2023-01-01', 'ACTIF', 0),
  ('d0000000-0000-4000-8000-000000000204', 'EMP-DEMO-06', '[Démo] Agent', 'Comptable 2', 'Comptable', 'Comptabilité', 'Comptabilité', 'RAF', '2025-01-01', 'ACTIF', 0),
  ('d0000000-0000-4000-8000-000000000205', 'EMP-DEMO-07', '[Démo] Agent', 'Technicien horticole 4', 'Technicien horticole', 'Programmes', 'Programmes', 'PROGRAMMES', '2025-01-01', 'ACTIF', 0),
  ('d0000000-0000-4000-8000-000000000206', 'EMP-DEMO-08', '[Démo] Agent', 'Superviseur 3', 'Superviseur', 'Programmes', 'Programmes', 'PROGRAMMES', '2025-01-01', 'ACTIF', 0),
  ('d0000000-0000-4000-8000-000000000207', 'EMP-DEMO-09', '[Démo] Agent', 'Ancien animateur', 'Animateur', 'Programmes', 'Programmes', 'PROGRAMMES', '2024-01-01', 'PARTI', 0),
  ('d0000000-0000-4000-8000-000000000208', 'EMP-DEMO-10', '[Démo] Agent', 'Ancienne technicienne', 'Technicienne', 'Programmes', 'Programmes', 'PROGRAMMES', '2024-01-01', 'PARTI', 0),
  ('d0000000-0000-4000-8000-000000000209', 'EMP-DEMO-11', '[Démo] Agent', 'Ancien chauffeur', 'Chauffeur', 'Logistique', 'Logistique', 'RAF', '2024-01-01', 'PARTI', 0);

-- ── 3. Contrats ────────────────────────────────────────────────────────────
INSERT INTO contrats (id, employe_id, type_contrat, date_debut, date_fin, poste, salaire, salaire_base, devise, statut) VALUES
  ('d0000000-0000-4000-8000-000000000211', 'd0000000-0000-4000-8000-000000000201', 'CDD', '2025-01-01', '2027-09-30', 'Animatrice', 500000, 500000, 'XOF', 'ACTIF'),
  ('d0000000-0000-4000-8000-000000000212', 'd0000000-0000-4000-8000-000000000202', 'CDD', '2025-03-01', '2027-06-30', 'Animateur', 500000, 500000, 'XOF', 'ACTIF'),
  ('d0000000-0000-4000-8000-000000000213', 'd0000000-0000-4000-8000-000000000203', 'CDI', '2023-01-01', NULL, 'Chauffeur', 500000, 500000, 'XOF', 'ACTIF'),
  ('d0000000-0000-4000-8000-000000000214', 'd0000000-0000-4000-8000-000000000204', 'CDD', '2025-01-01', '2027-08-31', 'Comptable', 500000, 500000, 'XOF', 'ACTIF'),
  -- fin dans les 30 jours
  ('d0000000-0000-4000-8000-000000000215', 'd0000000-0000-4000-8000-000000000205', 'CDD', '2025-01-01', '2027-01-05', 'Technicien horticole', 300000, 300000, 'XOF', 'ACTIF'),
  -- contrat dépassé, la fiche reste en poste
  ('d0000000-0000-4000-8000-000000000216', 'd0000000-0000-4000-8000-000000000206', 'CDD', '2025-01-01', '2026-11-30', 'Superviseur', 450000, 450000, 'XOF', 'EXPIRE'),
  -- sortis
  ('d0000000-0000-4000-8000-000000000217', 'd0000000-0000-4000-8000-000000000207', 'CDD', '2024-01-01', '2026-10-31', 'Animateur', 400000, 400000, 'XOF', 'EXPIRE'),
  ('d0000000-0000-4000-8000-000000000218', 'd0000000-0000-4000-8000-000000000208', 'CDD', '2024-01-01', '2026-09-30', 'Technicienne', 400000, 400000, 'XOF', 'EXPIRE'),
  ('d0000000-0000-4000-8000-000000000219', 'd0000000-0000-4000-8000-000000000209', 'CDD', '2024-01-01', '2026-06-30', 'Chauffeur', 400000, 400000, 'XOF', 'RESILIE');

-- Contrats [Démo] du plan de trésorerie : la masse [Démo] reste à 4,3 M en décembre.
UPDATE contrats SET salaire_base = 1100000 WHERE id = 'd0000000-0000-4000-8000-0000000000e3';
UPDATE contrats SET salaire_base =  900000 WHERE id = 'd0000000-0000-4000-8000-0000000000e4';

-- ── 4. Soldes 2026 des nouvelles fiches actives ────────────────────────────
INSERT INTO soldes_conges (employe_id, annee, acquis) VALUES
  ('d0000000-0000-4000-8000-000000000201', 2026, 30),
  ('d0000000-0000-4000-8000-000000000202', 2026, 30),
  ('d0000000-0000-4000-8000-000000000203', 2026, 30),
  ('d0000000-0000-4000-8000-000000000204', 2026, 30),
  ('d0000000-0000-4000-8000-000000000205', 2026, 24),
  ('d0000000-0000-4000-8000-000000000206', 2026, 30);

-- ── 5. Congés ──────────────────────────────────────────────────────────────
-- Validés par la RAF (compte d78cc99c). nb_jours = jours ouvrés hors fériés.
INSERT INTO demandes_conge (id, employe_id, type_conge, date_debut, date_fin, nb_jours, motif, statut, valide_par_raf, date_validation_raf, created_at)
SELECT id::uuid, employe_id::uuid, type_conge::type_conge, d1::date, d2::date, pg_temp.jours_ouvres(d1::date, d2::date),
       motif, statut::statut_conge,
       CASE WHEN statut = 'APPROUVE' THEN 'd78cc99c-01c3-49d8-b7aa-c05727d8e422'::uuid END,
       CASE WHEN statut = 'APPROUVE' THEN cree::timestamp + interval '1 day' END,
       cree::timestamp
FROM (VALUES
  -- en congé le 09/12/2026
  ('d0000000-0000-4000-8000-000000000241', 'd0000000-0000-4000-8000-000000000201', 'MATERNITE',    '2026-09-14', '2026-12-17', '[Démo] Congé de maternité',      'APPROUVE',   '2026-08-20 09:00'),
  ('d0000000-0000-4000-8000-000000000242', 'd0000000-0000-4000-8000-000000000202', 'ANNUEL',       '2026-12-07', '2026-12-11', '[Démo] Congé annuel',            'APPROUVE',   '2026-11-20 09:00'),
  ('d0000000-0000-4000-8000-000000000243', 'd0000000-0000-4000-8000-000000000203', 'MALADIE',      '2026-12-08', '2026-12-10', '[Démo] Arrêt maladie',           'APPROUVE',   '2026-12-08 08:00'),
  -- autres absences de décembre
  ('d0000000-0000-4000-8000-000000000244', 'd0000000-0000-4000-8000-000000000206', 'EXCEPTIONNEL', '2026-12-15', '2026-12-16', '[Démo] Événement familial',      'APPROUVE',   '2026-12-01 09:00'),
  ('d0000000-0000-4000-8000-000000000245', 'd0000000-0000-4000-8000-0000000000e1', 'ANNUEL',       '2026-12-28', '2026-12-31', '[Démo] Congé de fin d''année',   'APPROUVE',   '2026-11-25 09:00'),
  -- congés pris plus tôt dans l'année
  ('d0000000-0000-4000-8000-000000000246', 'd0000000-0000-4000-8000-000000000205', 'ANNUEL',       '2026-10-05', '2026-10-30', '[Démo] Congé annuel',            'APPROUVE',   '2026-09-15 09:00'),
  ('d0000000-0000-4000-8000-000000000247', 'd0000000-0000-4000-8000-000000000205', 'ANNUEL',       '2026-11-02', '2026-11-03', '[Démo] Congé annuel',            'APPROUVE',   '2026-10-26 09:00'),
  ('d0000000-0000-4000-8000-000000000248', 'd0000000-0000-4000-8000-000000000204', 'ANNUEL',       '2026-07-06', '2026-07-17', '[Démo] Congé annuel',            'APPROUVE',   '2026-06-15 09:00'),
  -- à valider : solde négatif (24 acquis, 22 pris, 3 demandés)
  ('d0000000-0000-4000-8000-00000000024a', 'd0000000-0000-4000-8000-000000000205', 'ANNUEL',       '2026-12-16', '2026-12-18', '[Démo] Congé annuel',            'EN_ATTENTE', '2026-12-07 10:00'),
  -- à valider : chevauche le congé du 28 au 31/12
  ('d0000000-0000-4000-8000-000000000249', 'd0000000-0000-4000-8000-000000000204', 'ANNUEL',       '2026-12-21', '2026-12-31', '[Démo] Congé de fin d''année',   'EN_ATTENTE', '2026-12-08 09:00')
) AS v(id, employe_id, type_conge, d1, d2, motif, statut, cree);

-- Étape ouverte dans le moteur pour les 2 demandes à valider (circuit CONGE : la RAF).
INSERT INTO etape_demande (type_demande, demande_id, demandeur_id, phase, ordre, role_valideur, libelle, statut, created_at)
SELECT 'CONGE', id, NULL, 'DEMANDE', 1, 'ROLE_RAF', 'Approbation du RAF', 'EN_ATTENTE', created_at
FROM demandes_conge WHERE id IN ('d0000000-0000-4000-8000-000000000249', 'd0000000-0000-4000-8000-00000000024a');

-- ── 6. Équipes des 6 projets [Démo] ────────────────────────────────────────
INSERT INTO equipe_projet_employes (projet_id, employe_id, poste_sur_projet, fonction, date_debut, date_fin)
SELECT projet::uuid, employe::uuid, poste, CASE WHEN poste = 'Chargé de projet' THEN 'CHARGE_PROJET' ELSE 'MEMBRE' END,
       d1::date, d2::date
FROM (VALUES
  -- Innovation déchets des marchés (PROJ-DEMO-001)
  ('d0000000-0000-4000-8000-000000000001', '0a19164e-869b-4580-93e0-cc53f4bccaa1', 'RP',                          '2025-01-01', '2027-12-31'),
  ('d0000000-0000-4000-8000-000000000001', 'd6f309ee-9e93-424a-9341-ea2c71e2bc23', 'Chargé de suivi-évaluation',  '2025-01-01', '2027-12-31'),
  ('d0000000-0000-4000-8000-000000000001', 'd0000000-0000-4000-8000-000000000201', 'Animateur',                   '2025-03-01', '2027-12-31'),
  ('d0000000-0000-4000-8000-000000000001', 'd0000000-0000-4000-8000-000000000202', 'Animateur',                   '2025-03-01', '2027-12-31'),
  ('d0000000-0000-4000-8000-000000000001', '22cfc0e1-d0e2-4f1c-8fbd-0d3826e40ffc', 'Superviseur',                 '2025-01-01', '2027-12-31'),
  ('d0000000-0000-4000-8000-000000000001', 'd22c557c-a1bc-44e6-9879-62bfd242f186', 'Technicien',                  '2025-06-01', '2027-12-31'),
  -- Leadership des femmes (PROJ-DEMO-002)
  ('d0000000-0000-4000-8000-000000000002', '0a19164e-869b-4580-93e0-cc53f4bccaa1', 'RP',                          '2025-01-01', '2027-12-31'),
  ('d0000000-0000-4000-8000-000000000002', 'a99045fd-e61d-4479-ace8-94db654487f3', 'Animateur',                   '2025-01-01', '2027-12-31'),
  ('d0000000-0000-4000-8000-000000000002', 'd0000000-0000-4000-8000-0000000000e2', 'Chargé de suivi-évaluation',  '2025-01-01', '2027-12-31'),
  ('d0000000-0000-4000-8000-000000000002', '413c4181-17d2-4763-ba61-54df3373d3de', 'Animateur',                   '2025-04-01', '2027-06-30'),
  -- Droit à l'alimentation MYF (PROJ-DEMO-003)
  ('d0000000-0000-4000-8000-000000000221', '0a19164e-869b-4580-93e0-cc53f4bccaa1', 'RP',                          '2025-01-01', '2027-12-31'),
  ('d0000000-0000-4000-8000-000000000221', 'c36799c8-d031-419f-97f2-a2a2c3a25c3a', 'Chargé de projet',            '2025-01-01', '2027-12-31'),
  ('d0000000-0000-4000-8000-000000000221', 'd0000000-0000-4000-8000-000000000205', 'Technicien',                  '2025-01-01', '2027-12-31'),
  ('d0000000-0000-4000-8000-000000000221', '20d377de-c9af-4fb7-aef9-bb5882b16fc8', 'Animateur',                   '2025-01-01', '2027-12-31'),
  ('d0000000-0000-4000-8000-000000000221', 'd6f309ee-9e93-424a-9341-ea2c71e2bc23', 'Chargé de suivi-évaluation',  '2025-01-01', '2026-12-31'),
  -- FtF Demal Niaamanteeri (PROJ-DEMO-004)
  ('d0000000-0000-4000-8000-000000000222', '0a19164e-869b-4580-93e0-cc53f4bccaa1', 'RP',                          '2025-01-01', '2027-12-31'),
  ('d0000000-0000-4000-8000-000000000222', '4e1fa375-3cfa-4569-926b-57d08f989319', 'Chargé de projet',            '2025-01-01', '2027-12-31'),
  ('d0000000-0000-4000-8000-000000000222', 'd0000000-0000-4000-8000-000000000206', 'Superviseur',                 '2025-01-01', '2027-12-31'),
  ('d0000000-0000-4000-8000-000000000222', '859e7d84-222d-4f2b-81fd-fdc92dd19dd9', 'Technicien',                  '2025-02-01', '2027-12-31'),
  -- Un village en marche (PROJ-DEMO-005) : aucun contrat ne finit avant le projet
  ('d0000000-0000-4000-8000-000000000223', '0a19164e-869b-4580-93e0-cc53f4bccaa1', 'RP',                          '2025-01-01', '2027-12-31'),
  ('d0000000-0000-4000-8000-000000000223', '30159dd6-4dd4-4eca-b768-077f26f85712', 'Technicien',                  '2025-01-01', '2027-12-31'),
  ('d0000000-0000-4000-8000-000000000223', '72d603a4-516d-4bc2-a712-2f61e4b9aa20', 'Animateur',                   '2025-01-01', '2027-12-31'),
  -- Approche commune Kéréwane, Pata, Niaming (PROJ-DEMO-006)
  ('d0000000-0000-4000-8000-000000000224', '327ad31b-c180-475b-8f35-c71e048f1440', 'RP',                          '2025-01-01', '2027-12-31'),
  ('d0000000-0000-4000-8000-000000000224', '8f1837b0-4b72-49d6-b78d-a9e4bb6248b2', 'Chargé de projet',            '2025-01-01', '2027-12-31'),
  ('d0000000-0000-4000-8000-000000000224', 'f910baf9-7c76-4fe5-a97b-db977eac6ef5', 'Technicien',                  '2025-01-01', '2027-12-31'),
  ('d0000000-0000-4000-8000-000000000224', 'd0000000-0000-4000-8000-0000000000e1', 'Superviseur',                 '2025-01-01', '2027-12-31'),
  ('d0000000-0000-4000-8000-000000000224', 'd0000000-0000-4000-8000-000000000202', 'Animateur',                   '2025-03-01', '2027-12-31'),
  ('d0000000-0000-4000-8000-000000000224', '22cfc0e1-d0e2-4f1c-8fbd-0d3826e40ffc', 'Superviseur',                 '2025-01-01', '2027-12-31'),
  ('d0000000-0000-4000-8000-000000000224', 'a99045fd-e61d-4479-ace8-94db654487f3', 'Animateur',                   '2025-01-01', '2027-12-31')
) AS v(projet, employe, poste, d1, d2);

-- ── 7. Campagne d'évaluations 2026 ─────────────────────────────────────────
INSERT INTO campagnes_evaluation (id, annee, date_cloture)
VALUES ('d0000000-0000-4000-8000-000000000230', 2026, '2026-12-31');

-- Une évaluation par fiche active (38). Évaluateurs : RP (9b2e8eaa) pour les Programmes, Directrice
-- exécutive (66ea6957) pour la direction, le suivi-évaluation, la RAF et le RP, RAF (d78cc99c) pour les
-- autres services. La fiche de la Directrice exécutive reste à planifier, sans évaluateur.
-- Rangs 1 à 22 : réalisées ; 23 à 28 : en retard ; 29 à 32 : planifiées ; 33 à 38 : à planifier.
INSERT INTO evaluations (employe_id, evaluateur_id, periode, statut, note_globale, commentaires,
                         date_evaluation, campagne_id, date_prevue, etape)
SELECT a.id,
       CASE WHEN a.matricule = 'EMP-2026-769' THEN NULL
            WHEN a.matricule IN ('EMP-2026-509', 'EMP-2026-352') THEN '66ea6957-af77-4366-8c02-9c5165916fa9'::uuid
            WHEN a.departement = 'Programmes' THEN '9b2e8eaa-7252-4878-b1dd-b8f43529fb18'::uuid
            WHEN a.departement IN ('Secrétariat exécutif', 'Suivi-évaluation') THEN '66ea6957-af77-4366-8c02-9c5165916fa9'::uuid
            ELSE 'd78cc99c-01c3-49d8-b7aa-c05727d8e422'::uuid END,
       '2026',
       (CASE WHEN a.rn <= 22 THEN 'VALIDEE' ELSE 'EN_COURS' END)::statut_eval,
       CASE WHEN a.rn <= 22 THEN (ARRAY[4.2, 3.8, 3.1, 3.5, 4.0, 3.3, 3.6, 3.9, 3.2, 3.7, 3.4])[((a.rn - 1) % 11) + 1] END,
       '[Démo] Campagne 2026',
       CASE WHEN a.rn <= 22 THEN DATE '2026-10-26' + a.rn::int END,
       'd0000000-0000-4000-8000-000000000230',
       CASE WHEN a.rn <= 22 THEN DATE '2026-10-26' + a.rn::int
            WHEN a.rn <= 28 THEN DATE '2026-11-23' + ((a.rn - 23) * 2)::int
            WHEN a.rn <= 32 THEN DATE '2026-12-11' + ((a.rn - 29) * 2)::int END,
       CASE WHEN a.rn <= 22 THEN 'REALISEE' WHEN a.rn <= 32 THEN 'PLANIFIEE' ELSE 'A_PLANIFIER' END
FROM (
  SELECT e.id, e.matricule, e.departement,
         row_number() OVER (ORDER BY (e.matricule = 'EMP-2026-769'), e.matricule) AS rn
  FROM employes e WHERE e.is_deleted = false AND cast(e.statut AS text) = 'ACTIF'
) a;

-- ── 8. Contrôles : tout est annulé si un chiffre attendu ne tombe pas juste ─
DO $$
DECLARE
  actifs INT; sortis INT; en_conge INT; a_valider INT; absents INT; dont_a_valider INT;
  fins30 INT; depasses INT; evals INT; realisees INT; retard INT; planifiees INT; a_planifier INT;
  moyenne NUMERIC; solde_tech NUMERIC;
BEGIN
  SELECT count(*) INTO actifs FROM employes WHERE is_deleted = false AND cast(statut AS text) = 'ACTIF';
  SELECT count(*) INTO sortis FROM employes WHERE is_deleted = false AND cast(statut AS text) = 'PARTI';
  SELECT count(DISTINCT dc.employe_id) INTO en_conge FROM demandes_conge dc JOIN employes e ON e.id = dc.employe_id
    WHERE dc.is_deleted = false AND cast(e.statut AS text) = 'ACTIF' AND cast(dc.statut AS text) = 'APPROUVE'
      AND DATE '2026-12-09' BETWEEN dc.date_debut AND dc.date_fin;
  SELECT count(*) INTO a_valider FROM demandes_conge WHERE is_deleted = false AND cast(statut AS text) = 'EN_ATTENTE';
  SELECT count(DISTINCT employe_id), count(DISTINCT employe_id) FILTER (WHERE cast(statut AS text) = 'EN_ATTENTE')
    INTO absents, dont_a_valider FROM demandes_conge
    WHERE is_deleted = false AND cast(statut AS text) IN ('APPROUVE', 'EN_ATTENTE')
      AND date_debut <= DATE '2026-12-20' AND date_fin >= DATE '2026-12-14';
  SELECT count(*) INTO fins30 FROM contrats c JOIN employes e ON e.id = c.employe_id
    WHERE c.is_deleted = false AND cast(c.statut AS text) = 'ACTIF' AND cast(e.statut AS text) = 'ACTIF'
      AND c.date_fin BETWEEN DATE '2026-12-09' AND DATE '2026-12-09' + 30;
  SELECT count(*) INTO depasses FROM employes e
    WHERE e.is_deleted = false AND cast(e.statut AS text) = 'ACTIF'
      AND (SELECT max(c.date_fin) FROM contrats c WHERE c.employe_id = e.id AND c.is_deleted = false) < DATE '2026-12-09'
      AND NOT EXISTS (SELECT 1 FROM contrats c WHERE c.employe_id = e.id AND c.is_deleted = false AND c.date_fin IS NULL);
  SELECT count(*), count(*) FILTER (WHERE etape = 'REALISEE'),
         count(*) FILTER (WHERE etape <> 'REALISEE' AND date_prevue < DATE '2026-12-09'),
         count(*) FILTER (WHERE etape = 'PLANIFIEE' AND date_prevue >= DATE '2026-12-09'),
         count(*) FILTER (WHERE etape = 'A_PLANIFIER'),
         round(avg(note_globale) FILTER (WHERE etape = 'REALISEE'), 1)
    INTO evals, realisees, retard, planifiees, a_planifier, moyenne
    FROM evaluations WHERE campagne_id = 'd0000000-0000-4000-8000-000000000230';
  SELECT s.acquis - coalesce((SELECT sum(nb_jours) FROM demandes_conge d WHERE d.employe_id = s.employe_id
           AND cast(d.statut AS text) = 'APPROUVE' AND cast(d.type_conge AS text) = 'ANNUEL'
           AND extract(year FROM d.date_debut) = 2026), 0)
    INTO solde_tech FROM soldes_conges s WHERE s.employe_id = 'd0000000-0000-4000-8000-000000000205' AND s.annee = 2026;

  RAISE NOTICE 'actifs % sortis % en_conge % a_valider % absents % (dont %) fins30 % depasses % evals % realisees % retard % planifiees % a_planifier % moyenne % solde_tech %',
    actifs, sortis, en_conge, a_valider, absents, dont_a_valider, fins30, depasses, evals, realisees, retard, planifiees, a_planifier, moyenne, solde_tech;

  IF actifs <> 38 OR sortis <> 3 OR en_conge <> 3 OR a_valider <> 2 OR absents <> 3 OR dont_a_valider <> 1
     OR fins30 <> 2 OR depasses <> 1 OR evals <> 38 OR realisees <> 22 OR retard <> 6 OR planifiees <> 4
     OR a_planifier <> 6 OR moyenne <> 3.6 OR solde_tech <> 2 THEN
    RAISE EXCEPTION 'Chiffres de démo inattendus, rien n''est enregistré : actifs % sortis % conge % attente % absents %/% fins30 % depasses % evals %/%/%/%/% moy % solde %',
      actifs, sortis, en_conge, a_valider, absents, dont_a_valider, fins30, depasses, evals, realisees, retard, planifiees, a_planifier, moyenne, solde_tech;
  END IF;
END $$;

COMMIT;
