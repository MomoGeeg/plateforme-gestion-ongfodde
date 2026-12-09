-- Trésorerie : données de démonstration [Démo] (09/12/2026). À exécuter après 2026-12-18_tresorerie_mouvements.sql.
-- Comptes [Démo] : ordre d'affichage, banque, plafond de la caisse (1 000 000 F).
-- Relevés : 13 par compte (31/12/2025, fin de mois janvier à novembre, 07/12/2026).
--   Soldes au 07/12/2026 : Principal 41,2 M · AECID 28,6 M · ChildFund 15,9 M · Caisse 0,7 M = 86,4 M.
--   ChildFund au 07/12 : solde_comptable = solde + 45 000 F (écart de rapprochement).
-- Mouvements : 126, cohérents avec les relevés (solde du mois = solde précédent + entrées - sorties).
-- Prévision à 30 jours (semaines du 07/12 au 03/01) :
--   conventions [Démo] AECID (PROJ-DEMO-001) et ChildFund (PROJ-DEMO-002), décaissements attendus
--   60 000 000 F le 16/12 et 12 000 000 F le 30/12 ;
--   appels de fonds [Démo] validés non décaissés : 9,4 M (semaine 1), 14,2 M (semaine 2), 21,5 M (semaine 3),
--   0,9 M (semaine 4) ; les salaires des contrats actifs (5,1 M au 28/12) s'ajoutent à la semaine 4.
-- Rejouable. Nettoyage : nettoyage_demo.sql.

BEGIN;

CREATE TEMP TABLE raf ON COMMIT DROP AS
SELECT u.id FROM users u
  JOIN user_roles ur ON ur.user_id = u.id
  JOIN roles r ON r.id = ur.role_id
 WHERE r.nom = 'ROLE_RAF' AND cast(u.statut as text) = 'ACTIF'
 ORDER BY u.created_at LIMIT 1;

UPDATE comptes_tresorerie c SET ordre_affichage = v.ordre, banque = v.banque, plafond = v.plafond::numeric
FROM (VALUES
  ('[Démo] Principal', 1, '[Banque 1]', NULL),
  ('[Démo] AECID',     2, '[Banque 1]', NULL),
  ('[Démo] ChildFund', 3, '[Banque 2]', NULL),
  ('[Démo] Caisse',    4, NULL,         '1000000')
) AS v(nom, ordre, banque, plafond)
WHERE c.nom_court = v.nom;

-- Relevés : 31/12/2025, fin de chaque mois de janvier à novembre (rapprochés), 07/12/2026 (non rapproché).
INSERT INTO releves_tresorerie (compte_id, date_releve, solde, rapproche, rapproche_par, date_rapprochement, solde_comptable)
SELECT c.id, v.d::date, v.solde, v.d <> '2026-12-07', CASE WHEN v.d <> '2026-12-07' THEN (SELECT id FROM raf) END,
       CASE WHEN v.d <> '2026-12-07' THEN v.d::date END, v.comptable
FROM comptes_tresorerie c JOIN (VALUES
  ('[Démo] Principal', '2025-12-31', 27400000, NULL::numeric),
  ('[Démo] Principal', '2026-01-31', 29200000, NULL::numeric),
  ('[Démo] Principal', '2026-02-28', 30600000, NULL::numeric),
  ('[Démo] Principal', '2026-03-31', 30200000, NULL::numeric),
  ('[Démo] Principal', '2026-04-30', 34800000, NULL::numeric),
  ('[Démo] Principal', '2026-05-31', 36000000, NULL::numeric),
  ('[Démo] Principal', '2026-06-30', 32800000, NULL::numeric),
  ('[Démo] Principal', '2026-07-31', 35700000, NULL::numeric),
  ('[Démo] Principal', '2026-08-31', 35600000, NULL::numeric),
  ('[Démo] Principal', '2026-09-30', 38600000, NULL::numeric),
  ('[Démo] Principal', '2026-10-31', 39830000, NULL::numeric),
  ('[Démo] Principal', '2026-11-30', 39350000, NULL::numeric),
  ('[Démo] Principal', '2026-12-07', 41200000, NULL::numeric),
  ('[Démo] AECID', '2025-12-31', 40000000, NULL::numeric),
  ('[Démo] AECID', '2026-01-31', 41000000, NULL::numeric),
  ('[Démo] AECID', '2026-02-28', 39500000, NULL::numeric),
  ('[Démo] AECID', '2026-03-31', 43000000, NULL::numeric),
  ('[Démo] AECID', '2026-04-30', 41000000, NULL::numeric),
  ('[Démo] AECID', '2026-05-31', 38500000, NULL::numeric),
  ('[Démo] AECID', '2026-06-30', 34000000, NULL::numeric),
  ('[Démo] AECID', '2026-07-31', 33000000, NULL::numeric),
  ('[Démo] AECID', '2026-08-31', 37000000, NULL::numeric),
  ('[Démo] AECID', '2026-09-30', 35000000, NULL::numeric),
  ('[Démo] AECID', '2026-10-31', 28070000, NULL::numeric),
  ('[Démo] AECID', '2026-11-30', 30450000, NULL::numeric),
  ('[Démo] AECID', '2026-12-07', 28600000, NULL::numeric),
  ('[Démo] ChildFund', '2025-12-31', 10000000, NULL::numeric),
  ('[Démo] ChildFund', '2026-01-31', 9500000, NULL::numeric),
  ('[Démo] ChildFund', '2026-02-28', 9000000, NULL::numeric),
  ('[Démo] ChildFund', '2026-03-31', 12500000, NULL::numeric),
  ('[Démo] ChildFund', '2026-04-30', 12000000, NULL::numeric),
  ('[Démo] ChildFund', '2026-05-31', 11400000, NULL::numeric),
  ('[Démo] ChildFund', '2026-06-30', 13000000, NULL::numeric),
  ('[Démo] ChildFund', '2026-07-31', 12400000, NULL::numeric),
  ('[Démo] ChildFund', '2026-08-31', 14000000, NULL::numeric),
  ('[Démo] ChildFund', '2026-09-30', 13400000, NULL::numeric),
  ('[Démo] ChildFund', '2026-10-31', 13000000, NULL::numeric),
  ('[Démo] ChildFund', '2026-11-30', 16200000, NULL::numeric),
  ('[Démo] ChildFund', '2026-12-07', 15900000, 15945000::numeric),
  ('[Démo] Caisse', '2025-12-31', 600000, NULL::numeric),
  ('[Démo] Caisse', '2026-01-31', 800000, NULL::numeric),
  ('[Démo] Caisse', '2026-02-28', 500000, NULL::numeric),
  ('[Démo] Caisse', '2026-03-31', 700000, NULL::numeric),
  ('[Démo] Caisse', '2026-04-30', 900000, NULL::numeric),
  ('[Démo] Caisse', '2026-05-31', 600000, NULL::numeric),
  ('[Démo] Caisse', '2026-06-30', 800000, NULL::numeric),
  ('[Démo] Caisse', '2026-07-31', 700000, NULL::numeric),
  ('[Démo] Caisse', '2026-08-31', 900000, NULL::numeric),
  ('[Démo] Caisse', '2026-09-30', 600000, NULL::numeric),
  ('[Démo] Caisse', '2026-10-31', 800000, NULL::numeric),
  ('[Démo] Caisse', '2026-11-30', 900000, NULL::numeric),
  ('[Démo] Caisse', '2026-12-07', 700000, NULL::numeric)
) AS v(nom, d, solde, comptable) ON v.nom = c.nom_court
ON CONFLICT (compte_id, date_releve) DO UPDATE SET solde = EXCLUDED.solde, rapproche = EXCLUDED.rapproche,
  rapproche_par = EXCLUDED.rapproche_par, date_rapprochement = EXCLUDED.date_rapprochement, solde_comptable = EXCLUDED.solde_comptable;

-- Mouvements (12 mois). Ils partent avec leur compte [Démo] (ON DELETE CASCADE).
INSERT INTO mouvements_tresorerie (compte_id, date_mouvement, libelle, projet_id, entree, sortie, statut_rapprochement, created_by)
SELECT c.id, v.d::date, v.libelle, v.projet::uuid, v.entree::numeric, v.sortie::numeric, v.statut, (SELECT id FROM raf)
FROM comptes_tresorerie c JOIN (VALUES
  ('[Démo] AECID', '2026-01-10', 'Versement AECID · janvier', 'd0000000-0000-4000-8000-000000000001', 7000000, NULL, 'RAPPROCHE'),
  ('[Démo] AECID', '2026-01-18', 'Activités Innovation déchets · janvier', 'd0000000-0000-4000-8000-000000000001', NULL, 3600000, 'RAPPROCHE'),
  ('[Démo] AECID', '2026-01-27', 'Achats Innovation déchets · janvier', 'd0000000-0000-4000-8000-000000000001', NULL, 2400000, 'RAPPROCHE'),
  ('[Démo] AECID', '2026-02-10', 'Versement AECID · février', 'd0000000-0000-4000-8000-000000000001', 4550000, NULL, 'RAPPROCHE'),
  ('[Démo] AECID', '2026-02-18', 'Activités Innovation déchets · février', 'd0000000-0000-4000-8000-000000000001', NULL, 3630000, 'RAPPROCHE'),
  ('[Démo] AECID', '2026-02-27', 'Achats Innovation déchets · février', 'd0000000-0000-4000-8000-000000000001', NULL, 2420000, 'RAPPROCHE'),
  ('[Démo] AECID', '2026-03-10', 'Versement AECID · mars', 'd0000000-0000-4000-8000-000000000001', 8050000, NULL, 'RAPPROCHE'),
  ('[Démo] AECID', '2026-03-18', 'Activités Innovation déchets · mars', 'd0000000-0000-4000-8000-000000000001', NULL, 2730000, 'RAPPROCHE'),
  ('[Démo] AECID', '2026-03-27', 'Achats Innovation déchets · mars', 'd0000000-0000-4000-8000-000000000001', NULL, 1820000, 'RAPPROCHE'),
  ('[Démo] AECID', '2026-04-10', 'Versement AECID · avril', 'd0000000-0000-4000-8000-000000000001', 6650000, NULL, 'RAPPROCHE'),
  ('[Démo] AECID', '2026-04-18', 'Activités Innovation déchets · avril', 'd0000000-0000-4000-8000-000000000001', NULL, 5190000, 'RAPPROCHE'),
  ('[Démo] AECID', '2026-04-27', 'Achats Innovation déchets · avril', 'd0000000-0000-4000-8000-000000000001', NULL, 3460000, 'RAPPROCHE'),
  ('[Démo] AECID', '2026-05-10', 'Versement AECID · mai', 'd0000000-0000-4000-8000-000000000001', 4375000, NULL, 'RAPPROCHE'),
  ('[Démo] AECID', '2026-05-18', 'Activités Innovation déchets · mai', 'd0000000-0000-4000-8000-000000000001', NULL, 4125000, 'RAPPROCHE'),
  ('[Démo] AECID', '2026-05-27', 'Achats Innovation déchets · mai', 'd0000000-0000-4000-8000-000000000001', NULL, 2750000, 'RAPPROCHE'),
  ('[Démo] AECID', '2026-06-10', 'Versement AECID · juin', 'd0000000-0000-4000-8000-000000000001', 3500000, NULL, 'RAPPROCHE'),
  ('[Démo] AECID', '2026-06-18', 'Activités Innovation déchets · juin', 'd0000000-0000-4000-8000-000000000001', NULL, 4800000, 'RAPPROCHE'),
  ('[Démo] AECID', '2026-06-27', 'Achats Innovation déchets · juin', 'd0000000-0000-4000-8000-000000000001', NULL, 3200000, 'RAPPROCHE'),
  ('[Démo] AECID', '2026-07-10', 'Versement AECID · juillet', 'd0000000-0000-4000-8000-000000000001', 6300000, NULL, 'RAPPROCHE'),
  ('[Démo] AECID', '2026-07-18', 'Activités Innovation déchets · juillet', 'd0000000-0000-4000-8000-000000000001', NULL, 4380000, 'RAPPROCHE'),
  ('[Démo] AECID', '2026-07-27', 'Achats Innovation déchets · juillet', 'd0000000-0000-4000-8000-000000000001', NULL, 2920000, 'RAPPROCHE'),
  ('[Démo] AECID', '2026-08-10', 'Versement AECID · août', 'd0000000-0000-4000-8000-000000000001', 6650000, NULL, 'RAPPROCHE'),
  ('[Démo] AECID', '2026-08-18', 'Activités Innovation déchets · août', 'd0000000-0000-4000-8000-000000000001', NULL, 1590000, 'RAPPROCHE'),
  ('[Démo] AECID', '2026-08-27', 'Achats Innovation déchets · août', 'd0000000-0000-4000-8000-000000000001', NULL, 1060000, 'RAPPROCHE'),
  ('[Démo] AECID', '2026-09-10', 'Versement AECID · septembre', 'd0000000-0000-4000-8000-000000000001', 6300000, NULL, 'RAPPROCHE'),
  ('[Démo] AECID', '2026-09-18', 'Activités Innovation déchets · septembre', 'd0000000-0000-4000-8000-000000000001', NULL, 4980000, 'RAPPROCHE'),
  ('[Démo] AECID', '2026-09-27', 'Achats Innovation déchets · septembre', 'd0000000-0000-4000-8000-000000000001', NULL, 3320000, 'RAPPROCHE'),
  ('[Démo] AECID', '2026-10-10', 'Versement AECID · octobre', 'd0000000-0000-4000-8000-000000000001', 3500000, NULL, 'RAPPROCHE'),
  ('[Démo] AECID', '2026-10-18', 'Activités Innovation déchets · octobre', 'd0000000-0000-4000-8000-000000000001', NULL, 6258000, 'RAPPROCHE'),
  ('[Démo] AECID', '2026-10-27', 'Achats Innovation déchets · octobre', 'd0000000-0000-4000-8000-000000000001', NULL, 4172000, 'RAPPROCHE'),
  ('[Démo] AECID', '2026-11-15', 'Collecte des déchets · [Prestataire]', 'd0000000-0000-4000-8000-000000000001', NULL, 3200000, 'RAPPROCHE'),
  ('[Démo] AECID', '2026-11-20', 'Tranche 2 AECID', 'd0000000-0000-4000-8000-000000000001', 6000000, NULL, 'RAPPROCHE'),
  ('[Démo] AECID', '2026-11-28', 'Avance SA-DEMO-04 · sensibilisation des commerçantes', 'd0000000-0000-4000-8000-000000000001', NULL, 420000, 'NON_RAPPROCHE'),
  ('[Démo] AECID', '2026-12-01', 'Achat bacs de tri · [Fournisseur A]', 'd0000000-0000-4000-8000-000000000001', NULL, 1850000, 'NON_RAPPROCHE'),
  ('[Démo] Caisse', '2026-01-10', 'Alimentation de la caisse · janvier', NULL, 600000, NULL, 'RAPPROCHE'),
  ('[Démo] Caisse', '2026-01-20', 'Menues dépenses du siège · janvier', NULL, NULL, 400000, 'RAPPROCHE'),
  ('[Démo] Caisse', '2026-02-10', 'Alimentation de la caisse · février', NULL, 390000, NULL, 'RAPPROCHE'),
  ('[Démo] Caisse', '2026-02-20', 'Menues dépenses du siège · février', NULL, NULL, 690000, 'RAPPROCHE'),
  ('[Démo] Caisse', '2026-03-10', 'Alimentation de la caisse · mars', NULL, 690000, NULL, 'RAPPROCHE'),
  ('[Démo] Caisse', '2026-03-20', 'Menues dépenses du siège · mars', NULL, NULL, 490000, 'RAPPROCHE'),
  ('[Démo] Caisse', '2026-04-10', 'Alimentation de la caisse · avril', NULL, 570000, NULL, 'RAPPROCHE'),
  ('[Démo] Caisse', '2026-04-20', 'Menues dépenses du siège · avril', NULL, NULL, 370000, 'RAPPROCHE'),
  ('[Démo] Caisse', '2026-05-10', 'Alimentation de la caisse · mai', NULL, 375000, NULL, 'RAPPROCHE'),
  ('[Démo] Caisse', '2026-05-20', 'Menues dépenses du siège · mai', NULL, NULL, 675000, 'RAPPROCHE'),
  ('[Démo] Caisse', '2026-06-10', 'Alimentation de la caisse · juin', NULL, 300000, NULL, 'RAPPROCHE'),
  ('[Démo] Caisse', '2026-06-20', 'Menues dépenses du siège · juin', NULL, NULL, 100000, 'RAPPROCHE'),
  ('[Démo] Caisse', '2026-07-10', 'Alimentation de la caisse · juillet', NULL, 540000, NULL, 'RAPPROCHE'),
  ('[Démo] Caisse', '2026-07-20', 'Menues dépenses du siège · juillet', NULL, NULL, 640000, 'RAPPROCHE'),
  ('[Démo] Caisse', '2026-08-10', 'Alimentation de la caisse · août', NULL, 570000, NULL, 'RAPPROCHE'),
  ('[Démo] Caisse', '2026-08-20', 'Menues dépenses du siège · août', NULL, NULL, 370000, 'RAPPROCHE'),
  ('[Démo] Caisse', '2026-09-10', 'Alimentation de la caisse · septembre', NULL, 540000, NULL, 'RAPPROCHE'),
  ('[Démo] Caisse', '2026-09-20', 'Menues dépenses du siège · septembre', NULL, NULL, 840000, 'RAPPROCHE'),
  ('[Démo] Caisse', '2026-10-10', 'Alimentation de la caisse · octobre', NULL, 300000, NULL, 'RAPPROCHE'),
  ('[Démo] Caisse', '2026-10-20', 'Menues dépenses du siège · octobre', NULL, NULL, 100000, 'RAPPROCHE'),
  ('[Démo] Caisse', '2026-11-02', 'Alimentation de la caisse · novembre', NULL, 400000, NULL, 'RAPPROCHE'),
  ('[Démo] Caisse', '2026-11-12', 'Fournitures de bureau', NULL, NULL, 180000, 'RAPPROCHE'),
  ('[Démo] Caisse', '2026-11-22', 'Frais de transport · équipe terrain', NULL, NULL, 120000, 'RAPPROCHE'),
  ('[Démo] Caisse', '2026-12-02', 'Petites réparations du siège', NULL, NULL, 200000, 'NON_RAPPROCHE'),
  ('[Démo] ChildFund', '2026-01-10', 'Versement ChildFund · janvier', 'd0000000-0000-4000-8000-000000000002', 3400000, NULL, 'RAPPROCHE'),
  ('[Démo] ChildFund', '2026-01-18', 'Activités Leadership des femmes · janvier', 'd0000000-0000-4000-8000-000000000002', NULL, 2340000, 'RAPPROCHE'),
  ('[Démo] ChildFund', '2026-01-27', 'Achats Leadership des femmes · janvier', 'd0000000-0000-4000-8000-000000000002', NULL, 1560000, 'RAPPROCHE'),
  ('[Démo] ChildFund', '2026-02-10', 'Versement ChildFund · février', 'd0000000-0000-4000-8000-000000000002', 2210000, NULL, 'RAPPROCHE'),
  ('[Démo] ChildFund', '2026-02-18', 'Activités Leadership des femmes · février', 'd0000000-0000-4000-8000-000000000002', NULL, 1626000, 'RAPPROCHE'),
  ('[Démo] ChildFund', '2026-02-27', 'Achats Leadership des femmes · février', 'd0000000-0000-4000-8000-000000000002', NULL, 1084000, 'RAPPROCHE'),
  ('[Démo] ChildFund', '2026-03-10', 'Versement ChildFund · mars', 'd0000000-0000-4000-8000-000000000002', 3910000, NULL, 'RAPPROCHE'),
  ('[Démo] ChildFund', '2026-03-18', 'Activités Leadership des femmes · mars', 'd0000000-0000-4000-8000-000000000002', NULL, 246000, 'RAPPROCHE'),
  ('[Démo] ChildFund', '2026-03-27', 'Achats Leadership des femmes · mars', 'd0000000-0000-4000-8000-000000000002', NULL, 164000, 'RAPPROCHE'),
  ('[Démo] ChildFund', '2026-04-10', 'Versement ChildFund · avril', 'd0000000-0000-4000-8000-000000000002', 3230000, NULL, 'RAPPROCHE'),
  ('[Démo] ChildFund', '2026-04-18', 'Activités Leadership des femmes · avril', 'd0000000-0000-4000-8000-000000000002', NULL, 2238000, 'RAPPROCHE'),
  ('[Démo] ChildFund', '2026-04-27', 'Achats Leadership des femmes · avril', 'd0000000-0000-4000-8000-000000000002', NULL, 1492000, 'RAPPROCHE'),
  ('[Démo] ChildFund', '2026-05-10', 'Versement ChildFund · mai', 'd0000000-0000-4000-8000-000000000002', 2125000, NULL, 'RAPPROCHE'),
  ('[Démo] ChildFund', '2026-05-18', 'Activités Leadership des femmes · mai', 'd0000000-0000-4000-8000-000000000002', NULL, 1635000, 'RAPPROCHE'),
  ('[Démo] ChildFund', '2026-05-27', 'Achats Leadership des femmes · mai', 'd0000000-0000-4000-8000-000000000002', NULL, 1090000, 'RAPPROCHE'),
  ('[Démo] ChildFund', '2026-06-10', 'Versement ChildFund · juin', 'd0000000-0000-4000-8000-000000000002', 1700000, NULL, 'RAPPROCHE'),
  ('[Démo] ChildFund', '2026-06-18', 'Activités Leadership des femmes · juin', 'd0000000-0000-4000-8000-000000000002', NULL, 60000, 'RAPPROCHE'),
  ('[Démo] ChildFund', '2026-06-27', 'Achats Leadership des femmes · juin', 'd0000000-0000-4000-8000-000000000002', NULL, 40000, 'RAPPROCHE'),
  ('[Démo] ChildFund', '2026-07-10', 'Versement ChildFund · juillet', 'd0000000-0000-4000-8000-000000000002', 3060000, NULL, 'RAPPROCHE'),
  ('[Démo] ChildFund', '2026-07-18', 'Activités Leadership des femmes · juillet', 'd0000000-0000-4000-8000-000000000002', NULL, 2196000, 'RAPPROCHE'),
  ('[Démo] ChildFund', '2026-07-27', 'Achats Leadership des femmes · juillet', 'd0000000-0000-4000-8000-000000000002', NULL, 1464000, 'RAPPROCHE'),
  ('[Démo] ChildFund', '2026-08-10', 'Versement ChildFund · août', 'd0000000-0000-4000-8000-000000000002', 3230000, NULL, 'RAPPROCHE'),
  ('[Démo] ChildFund', '2026-08-18', 'Activités Leadership des femmes · août', 'd0000000-0000-4000-8000-000000000002', NULL, 978000, 'RAPPROCHE'),
  ('[Démo] ChildFund', '2026-08-27', 'Achats Leadership des femmes · août', 'd0000000-0000-4000-8000-000000000002', NULL, 652000, 'RAPPROCHE'),
  ('[Démo] ChildFund', '2026-09-10', 'Versement ChildFund · septembre', 'd0000000-0000-4000-8000-000000000002', 3060000, NULL, 'RAPPROCHE'),
  ('[Démo] ChildFund', '2026-09-18', 'Activités Leadership des femmes · septembre', 'd0000000-0000-4000-8000-000000000002', NULL, 2196000, 'RAPPROCHE'),
  ('[Démo] ChildFund', '2026-09-27', 'Achats Leadership des femmes · septembre', 'd0000000-0000-4000-8000-000000000002', NULL, 1464000, 'RAPPROCHE'),
  ('[Démo] ChildFund', '2026-10-10', 'Versement ChildFund · octobre', 'd0000000-0000-4000-8000-000000000002', 1700000, NULL, 'RAPPROCHE'),
  ('[Démo] ChildFund', '2026-10-18', 'Activités Leadership des femmes · octobre', 'd0000000-0000-4000-8000-000000000002', NULL, 1260000, 'RAPPROCHE'),
  ('[Démo] ChildFund', '2026-10-27', 'Achats Leadership des femmes · octobre', 'd0000000-0000-4000-8000-000000000002', NULL, 840000, 'RAPPROCHE'),
  ('[Démo] ChildFund', '2026-11-06', 'Tranche 3 ChildFund', 'd0000000-0000-4000-8000-000000000002', 4500000, NULL, 'RAPPROCHE'),
  ('[Démo] ChildFund', '2026-11-14', 'Atelier de restitution · [Prestataire]', 'd0000000-0000-4000-8000-000000000002', NULL, 855000, 'ECART'),
  ('[Démo] ChildFund', '2026-11-25', 'Achat de semences · [Fournisseur B]', 'd0000000-0000-4000-8000-000000000002', NULL, 445000, 'PIECE_MANQUANTE'),
  ('[Démo] ChildFund', '2026-12-04', 'Carburant mission Kolda', 'd0000000-0000-4000-8000-000000000002', NULL, 300000, 'NON_RAPPROCHE'),
  ('[Démo] Principal', '2026-01-10', 'Frais de gestion des conventions · janvier', NULL, 9000000, NULL, 'RAPPROCHE'),
  ('[Démo] Principal', '2026-01-18', 'Salaires du mois · janvier', NULL, NULL, 4320000, 'RAPPROCHE'),
  ('[Démo] Principal', '2026-01-27', 'Loyer et charges du siège · janvier', NULL, NULL, 2880000, 'RAPPROCHE'),
  ('[Démo] Principal', '2026-02-10', 'Frais de gestion des conventions · février', NULL, 5850000, NULL, 'RAPPROCHE'),
  ('[Démo] Principal', '2026-02-18', 'Salaires du mois · février', NULL, NULL, 2670000, 'RAPPROCHE'),
  ('[Démo] Principal', '2026-02-27', 'Loyer et charges du siège · février', NULL, NULL, 1780000, 'RAPPROCHE'),
  ('[Démo] Principal', '2026-03-10', 'Frais de gestion des conventions · mars', NULL, 10350000, NULL, 'RAPPROCHE'),
  ('[Démo] Principal', '2026-03-18', 'Salaires du mois · mars', NULL, NULL, 6450000, 'RAPPROCHE'),
  ('[Démo] Principal', '2026-03-27', 'Loyer et charges du siège · mars', NULL, NULL, 4300000, 'RAPPROCHE'),
  ('[Démo] Principal', '2026-04-10', 'Frais de gestion des conventions · avril', NULL, 8550000, NULL, 'RAPPROCHE'),
  ('[Démo] Principal', '2026-04-18', 'Salaires du mois · avril', NULL, NULL, 2370000, 'RAPPROCHE'),
  ('[Démo] Principal', '2026-04-27', 'Loyer et charges du siège · avril', NULL, NULL, 1580000, 'RAPPROCHE'),
  ('[Démo] Principal', '2026-05-10', 'Frais de gestion des conventions · mai', NULL, 5625000, NULL, 'RAPPROCHE'),
  ('[Démo] Principal', '2026-05-18', 'Salaires du mois · mai', NULL, NULL, 2655000, 'RAPPROCHE'),
  ('[Démo] Principal', '2026-05-27', 'Loyer et charges du siège · mai', NULL, NULL, 1770000, 'RAPPROCHE'),
  ('[Démo] Principal', '2026-06-10', 'Frais de gestion des conventions · juin', NULL, 4500000, NULL, 'RAPPROCHE'),
  ('[Démo] Principal', '2026-06-18', 'Salaires du mois · juin', NULL, NULL, 4620000, 'RAPPROCHE'),
  ('[Démo] Principal', '2026-06-27', 'Loyer et charges du siège · juin', NULL, NULL, 3080000, 'RAPPROCHE'),
  ('[Démo] Principal', '2026-07-10', 'Frais de gestion des conventions · juillet', NULL, 8100000, NULL, 'RAPPROCHE'),
  ('[Démo] Principal', '2026-07-18', 'Salaires du mois · juillet', NULL, NULL, 3120000, 'RAPPROCHE'),
  ('[Démo] Principal', '2026-07-27', 'Loyer et charges du siège · juillet', NULL, NULL, 2080000, 'RAPPROCHE'),
  ('[Démo] Principal', '2026-08-10', 'Frais de gestion des conventions · août', NULL, 8550000, NULL, 'RAPPROCHE'),
  ('[Démo] Principal', '2026-08-18', 'Salaires du mois · août', NULL, NULL, 5190000, 'RAPPROCHE'),
  ('[Démo] Principal', '2026-08-27', 'Loyer et charges du siège · août', NULL, NULL, 3460000, 'RAPPROCHE'),
  ('[Démo] Principal', '2026-09-10', 'Frais de gestion des conventions · septembre', NULL, 8100000, NULL, 'RAPPROCHE'),
  ('[Démo] Principal', '2026-09-18', 'Salaires du mois · septembre', NULL, NULL, 3060000, 'RAPPROCHE'),
  ('[Démo] Principal', '2026-09-27', 'Loyer et charges du siège · septembre', NULL, NULL, 2040000, 'RAPPROCHE'),
  ('[Démo] Principal', '2026-10-10', 'Frais de gestion des conventions · octobre', NULL, 4500000, NULL, 'RAPPROCHE'),
  ('[Démo] Principal', '2026-10-18', 'Salaires du mois · octobre', NULL, NULL, 1962000, 'RAPPROCHE'),
  ('[Démo] Principal', '2026-10-27', 'Loyer et charges du siège · octobre', NULL, NULL, 1308000, 'RAPPROCHE'),
  ('[Démo] Principal', '2026-11-10', 'Frais de gestion AECID', NULL, 2500000, NULL, 'RAPPROCHE'),
  ('[Démo] Principal', '2026-11-18', 'Loyer et charges du siège · novembre', NULL, NULL, 750000, 'RAPPROCHE'),
  ('[Démo] Principal', '2026-11-28', 'Salaires de novembre', NULL, NULL, 2230000, 'RAPPROCHE'),
  ('[Démo] Principal', '2026-12-03', 'Remboursement de frais · [Partenaire]', NULL, 1850000, NULL, 'NON_RAPPROCHE')
) AS v(nom, d, libelle, projet, entree, sortie, statut) ON v.nom = c.nom_court
WHERE NOT EXISTS (SELECT 1 FROM mouvements_tresorerie m WHERE m.compte_id = c.id);

-- Conventions [Démo] et leurs décaissements (tranches).
INSERT INTO financements (bailleur_id, projet_id, reference_convention, montant_accorde, devise, date_debut, date_fin, created_by)
SELECT b.id, v.projet::uuid, v.ref, v.montant, 'XOF', date '2026-01-01', date '2027-12-31', (SELECT id FROM raf)
FROM (VALUES
  ('AECID',     'd0000000-0000-4000-8000-000000000001', '[Démo] Convention AECID · Innovation déchets', 120000000),
  ('CHILDFUND', 'd0000000-0000-4000-8000-000000000002', '[Démo] Convention ChildFund · Leadership des femmes', 40000000)
) AS v(sigle, projet, ref, montant)
JOIN bailleurs b ON upper(b.sigle) = v.sigle AND b.is_deleted = false
WHERE NOT EXISTS (SELECT 1 FROM financements f WHERE f.reference_convention = v.ref);

INSERT INTO decaissements (financement_id, montant, date_prevue, date_effective, statut)
SELECT f.id, v.montant, v.prevue::date, v.effective::date, v.statut
FROM (VALUES
  ('[Démo] Convention AECID · Innovation déchets',         6000000, '2026-11-20', '2026-11-20', 'RECU'),
  ('[Démo] Convention AECID · Innovation déchets',        60000000, '2026-12-16', NULL,         'ATTENDU'),
  ('[Démo] Convention ChildFund · Leadership des femmes',  4500000, '2026-11-06', '2026-11-06', 'RECU'),
  ('[Démo] Convention ChildFund · Leadership des femmes', 12000000, '2026-12-30', NULL,         'ATTENDU')
) AS v(ref, montant, prevue, effective, statut)
JOIN financements f ON f.reference_convention = v.ref
WHERE NOT EXISTS (SELECT 1 FROM decaissements d WHERE d.financement_id = f.id AND d.date_prevue = v.prevue::date);

-- Appels de fonds [Démo] (AF-DEMO-01 est déjà décaissé : avance du 28/11).
INSERT INTO appels_fonds (numero, projet_id, sous_activite_id, avance_id, libelle, montant, date_decaissement_prevue, statut, created_by)
SELECT v.numero, 'd0000000-0000-4000-8000-000000000001', v.sa::uuid, NULL, v.libelle, v.montant, v.prevue::date, 'VALIDE', (SELECT id FROM raf)
FROM (VALUES
  ('AF-DEMO-01', 'd0000000-0000-4000-8000-0000000000c4', '[Démo] Sensibilisation des commerçantes',      420000, '2026-11-28'),
  ('AF-DEMO-02', 'd0000000-0000-4000-8000-0000000000c5', '[Démo] Atelier avec les bouchers',            6200000, '2026-12-10'),
  ('AF-DEMO-03', 'd0000000-0000-4000-8000-0000000000c6', '[Démo] Visite des points de collecte',        3200000, '2026-12-11'),
  ('AF-DEMO-04', 'd0000000-0000-4000-8000-0000000000c7', '[Démo] Formation des relais de marché',      14200000, '2026-12-17'),
  ('AF-DEMO-05', 'd0000000-0000-4000-8000-0000000000c8', '[Démo] Sensibilisation nocturne',            21500000, '2026-12-23'),
  ('AF-DEMO-06', 'd0000000-0000-4000-8000-0000000000c3', '[Démo] Causerie sur le tri à la source',       900000, '2026-12-29')
) AS v(numero, sa, libelle, montant, prevue)
ON CONFLICT (numero) DO NOTHING;

-- Liens des mouvements vers leur tranche ou leur appel de fonds.
UPDATE mouvements_tresorerie m SET tranche_id = d.id
FROM decaissements d JOIN financements f ON f.id = d.financement_id
WHERE f.reference_convention LIKE '[Démo]%' AND d.statut = 'RECU' AND m.date_mouvement = d.date_effective
  AND m.entree = d.montant AND m.libelle LIKE 'Tranche%';

UPDATE mouvements_tresorerie m SET appel_fonds_id = a.id
FROM appels_fonds a
WHERE a.numero = 'AF-DEMO-01' AND m.date_mouvement = date '2026-11-28' AND m.sortie = 420000;

COMMIT;
