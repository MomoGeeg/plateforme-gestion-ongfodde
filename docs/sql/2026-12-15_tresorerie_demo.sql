-- Trésorerie : données de démonstration [Démo] (08/12/2026). À exécuter après 2026-12-15_tresorerie.sql.
-- Quatre comptes, deux relevés par compte :
--   31/10/2026 : relevé antérieur (historique), non rapproché ;
--   30/11/2026 : soldes de la maquette, rapprochés le 30/11/2026 par le compte RAF actif.
-- Total disponible : 86,4 M ; dernier rapprochement bancaire : 30/11/2026.
-- Les comptes AECID et ChildFund sont rattachés au bailleur s'il est enregistré (sinon vide).
-- Rejouable : ne recrée ni les comptes ni les relevés déjà présents. Nettoyage : nettoyage_demo.sql.

BEGIN;

INSERT INTO comptes_tresorerie (nom_court, type, banque, bailleur_id)
SELECT v.nom, v.type, v.banque,
       (SELECT b.id FROM bailleurs b
         WHERE v.bailleur IS NOT NULL AND b.is_deleted = false
           AND (upper(b.sigle) = v.bailleur OR upper(b.nom) LIKE '%' || v.bailleur || '%')
         ORDER BY b.created_at LIMIT 1)
FROM (VALUES
  ('[Démo] Principal', 'BANQUE', '[Démo] Banque', NULL),
  ('[Démo] AECID',     'BANQUE', '[Démo] Banque', 'AECID'),
  ('[Démo] ChildFund', 'BANQUE', '[Démo] Banque', 'CHILDFUND'),
  ('[Démo] Caisse',    'CAISSE', NULL,            NULL)
) AS v(nom, type, banque, bailleur)
WHERE NOT EXISTS (SELECT 1 FROM comptes_tresorerie WHERE nom_court LIKE '[Démo]%');

-- Relevé antérieur (fin octobre), non rapproché.
INSERT INTO releves_tresorerie (compte_id, date_releve, solde)
SELECT c.id, date '2026-10-31', v.solde
FROM comptes_tresorerie c
JOIN (VALUES
  ('[Démo] Principal', 38500000),
  ('[Démo] AECID',     31000000),
  ('[Démo] ChildFund', 17200000),
  ('[Démo] Caisse',      900000)
) AS v(nom, solde) ON v.nom = c.nom_court
ON CONFLICT (compte_id, date_releve) DO NOTHING;

-- Relevé du 30/11/2026 (soldes de la maquette), rapproché par le compte RAF actif.
INSERT INTO releves_tresorerie (compte_id, date_releve, solde, rapproche, rapproche_par, date_rapprochement)
SELECT c.id, date '2026-11-30', v.solde, true,
       (SELECT u.id FROM users u
          JOIN user_roles ur ON ur.user_id = u.id
          JOIN roles r ON r.id = ur.role_id
         WHERE r.nom = 'ROLE_RAF' AND cast(u.statut as text) = 'ACTIF'
         ORDER BY u.created_at LIMIT 1),
       date '2026-11-30'
FROM comptes_tresorerie c
JOIN (VALUES
  ('[Démo] Principal', 41200000),
  ('[Démo] AECID',     28600000),
  ('[Démo] ChildFund', 15900000),
  ('[Démo] Caisse',      700000)
) AS v(nom, solde) ON v.nom = c.nom_court
ON CONFLICT (compte_id, date_releve) DO NOTHING;

COMMIT;
