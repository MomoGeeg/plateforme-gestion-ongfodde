-- Plan de trésorerie : données [Démo] pour déc. 2026 - févr. 2027 (aujourd'hui : 09/12/2026).
-- Résultat attendu (M FCFA) :
--            Déc.    Janv.   Févr.
--   Début    86,4    111,9    93,5
--   Entrées  60,0     30,0    30,0   (ChildFund 60 | AEXCID 12 + GVA 18 | AECID 30)
--   Salaires  9,4      9,4     9,4   (contrats actifs : 5,1 réels + 4,3 [Démo])
--   AF        14,6     6,0     -
--   SA         8,0    30,0    35,0
--   Fonct.     2,5     3,0     3,0
--   Fin      111,9     93,5    76,1
-- À lancer après 2026-12-19_plan_tresorerie.sql. Rejouable.

BEGIN;

-- 1. Tranches attendues ------------------------------------------------------------------------
-- ChildFund : la tranche de 12 M au 30/12 devient 60 M au 15/12 ; convention portée à 80 M.
UPDATE financements SET montant_accorde = 80000000, updated_at = now()
 WHERE id = '00d0a633-d33a-4d47-84b3-854cb5f4eaa9';
UPDATE decaissements SET montant = 60000000, date_prevue = DATE '2026-12-15'
 WHERE id = 'ec0ba5a6-ec99-430b-a45a-fe3753071336';
-- AECID : la tranche de 60 M au 16/12 devient 30 M au 20/02/2027.
UPDATE decaissements SET montant = 30000000, date_prevue = DATE '2027-02-20'
 WHERE id = '3c191807-11f5-45e1-967c-f6b82fd6cc72';

-- AEXCID et Generalitat Valenciana : nouvelles conventions [Démo].
INSERT INTO financements (id, bailleur_id, projet_id, reference_convention, montant_accorde, devise, date_debut, date_fin)
SELECT 'd0000000-0000-4000-8000-0000000000f1', b.id, 'd0000000-0000-4000-8000-000000000002',
       '[Démo] Convention AEXCID · Leadership des femmes', 36000000, 'XOF', DATE '2026-07-01', DATE '2028-06-30'
  FROM bailleurs b WHERE b.sigle = 'AEXCID'
ON CONFLICT (id) DO NOTHING;
INSERT INTO financements (id, bailleur_id, projet_id, reference_convention, montant_accorde, devise, date_debut, date_fin)
SELECT 'd0000000-0000-4000-8000-0000000000f2', b.id, 'd0000000-0000-4000-8000-000000000001',
       '[Démo] Convention GVA · Innovation déchets', 54000000, 'XOF', DATE '2026-07-01', DATE '2028-06-30'
  FROM bailleurs b WHERE b.sigle = 'GVA'
ON CONFLICT (id) DO NOTHING;

INSERT INTO decaissements (id, financement_id, montant, date_prevue, statut) VALUES
  ('d0000000-0000-4000-8000-0000000000f3', 'd0000000-0000-4000-8000-0000000000f1', 12000000, DATE '2027-01-02', 'ATTENDU'),
  ('d0000000-0000-4000-8000-0000000000f4', 'd0000000-0000-4000-8000-0000000000f2', 18000000, DATE '2027-01-10', 'ATTENDU')
ON CONFLICT (id) DO UPDATE SET montant = EXCLUDED.montant, date_prevue = EXCLUDED.date_prevue, statut = EXCLUDED.statut;

-- 2. Appels de fonds validés : 14,6 M en déc. (02 + 03 + 04 + 06), 6,0 M en janv. (05) -----------
UPDATE appels_fonds SET montant = 4300000, updated_at = now() WHERE numero = 'AF-DEMO-04';
UPDATE appels_fonds SET montant = 6000000, date_decaissement_prevue = DATE '2027-01-14', updated_at = now()
 WHERE numero = 'AF-DEMO-05';

-- 3. Sous-activités validées sans appel de fonds : 8 M déc., 30 M janv., 35 M févr. -----------------
INSERT INTO activites (id, projet_id, parent_id, titre, responsable_id, date_prevu_debut, date_prevu_fin,
                       statut, type_activite, statut_validation, validee_par, date_validation, code, lieu)
SELECT v.id::uuid, 'd0000000-0000-4000-8000-000000000001', 'd0000000-0000-4000-8000-0000000000b1', v.titre,
       c7.responsable_id, v.d::date, v.d::date, 'PLANIFIEE', 'ACTIVITE', 'VALIDEE_RAF',
       c7.validee_par, now(), v.code, 'Kolda'
  FROM (VALUES
    ('d0000000-0000-4000-8000-0000000000c9', '[Démo] Distribution de kits de compostage',  '2026-12-21', 'SA-DEMO-09'),
    ('d0000000-0000-4000-8000-0000000000ca', '[Démo] Construction d''une aire de compostage', '2027-01-12', 'SA-DEMO-10'),
    ('d0000000-0000-4000-8000-0000000000cb', '[Démo] Formation des leaders femmes · 40 personnes', '2027-01-26', 'SA-DEMO-11'),
    ('d0000000-0000-4000-8000-0000000000cc', '[Démo] Achat de broyeurs de déchets',         '2027-02-09', 'SA-DEMO-12'),
    ('d0000000-0000-4000-8000-0000000000cd', '[Démo] Caravane de sensibilisation',          '2027-02-23', 'SA-DEMO-13')
  ) AS v(id, titre, d, code)
 CROSS JOIN (SELECT responsable_id, validee_par FROM activites WHERE id = 'd0000000-0000-4000-8000-0000000000c7') c7
ON CONFLICT (id) DO NOTHING;

DELETE FROM sous_activite_lignes WHERE activite_id IN (
  'd0000000-0000-4000-8000-0000000000c9','d0000000-0000-4000-8000-0000000000ca','d0000000-0000-4000-8000-0000000000cb',
  'd0000000-0000-4000-8000-0000000000cc','d0000000-0000-4000-8000-0000000000cd');
INSERT INTO sous_activite_lignes (activite_id, rubrique, quantite, unite, prix_unitaire, montant) VALUES
  ('d0000000-0000-4000-8000-0000000000c9', 'Kits de compostage',        1, 'lot',  8000000,  8000000),
  ('d0000000-0000-4000-8000-0000000000ca', 'Travaux de construction',   1, 'lot', 18000000, 18000000),
  ('d0000000-0000-4000-8000-0000000000cb', 'Formation et logistique',   1, 'lot', 12000000, 12000000),
  ('d0000000-0000-4000-8000-0000000000cc', 'Broyeurs',                  1, 'lot', 20000000, 20000000),
  ('d0000000-0000-4000-8000-0000000000cd', 'Caravane',                  1, 'lot', 15000000, 15000000);

-- 4. Salaires : 2 contrats [Démo] (4,3 M) qui s'ajoutent aux 11 contrats réels (5,1 M) -------------
INSERT INTO employes (id, matricule, nom, prenom, poste, departement, pole, date_embauche) VALUES
  ('d0000000-0000-4000-8000-0000000000e1', 'EMP-DEMO-01', '[Démo] Agent', 'Coordination', 'Coordinateur terrain', 'Programmes', 'PROGRAMMES', DATE '2026-01-01'),
  ('d0000000-0000-4000-8000-0000000000e2', 'EMP-DEMO-02', '[Démo] Agent', 'Suivi',        'Chargé de suivi',      'Programmes', 'PROGRAMMES', DATE '2026-01-01')
ON CONFLICT (id) DO NOTHING;
INSERT INTO contrats (id, employe_id, type_contrat, date_debut, date_fin, poste, statut, devise, salaire_base) VALUES
  ('d0000000-0000-4000-8000-0000000000e3', 'd0000000-0000-4000-8000-0000000000e1', 'CDD', DATE '2026-01-01', DATE '2027-12-31', 'Coordinateur terrain', 'ACTIF', 'XOF', 2300000),
  ('d0000000-0000-4000-8000-0000000000e4', 'd0000000-0000-4000-8000-0000000000e2', 'CDD', DATE '2026-01-01', DATE '2027-12-31', 'Chargé de suivi',      'ACTIF', 'XOF', 2000000)
ON CONFLICT (id) DO UPDATE SET salaire_base = EXCLUDED.salaire_base;

-- 5. Fonctionnement mensuel ---------------------------------------------------------------------
INSERT INTO previsions_fonctionnement (mois, montant) VALUES
  (DATE '2026-12-01', 2500000), (DATE '2027-01-01', 3000000), (DATE '2027-02-01', 3000000)
ON CONFLICT (mois) DO UPDATE SET montant = EXCLUDED.montant, updated_at = now();

COMMIT;
