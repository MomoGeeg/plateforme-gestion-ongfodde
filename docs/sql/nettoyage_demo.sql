-- Nettoyage des données de démonstration [Démo].
-- Chaque chantier qui ajoute des données [Démo] ajoute ici la suppression correspondante.
-- Ne couvre pour l'instant que les données ajoutées depuis le 07/12/2026 ; les données [Démo]
-- plus anciennes (programmes, projets, budget 2026, sous-activités) ne sont pas encore listées.

BEGIN;

-- Espace Comptabilité (2026-12-19_espace_comptable_demo.sql) : en premier, avant les comptes, conventions
-- et projets [Démo]. Tout ce qui a été créé porte un identifiant « dc000000- ». Les relevés ChildFund
-- modifiés et les mouvements masqués partent avec leur compte [Démo] ci-dessous.
DELETE FROM etape_demande WHERE demande_id::text LIKE 'dc000000-%';
DELETE FROM releve_operations WHERE id::text LIKE 'dc000000-%';
DELETE FROM mouvements_tresorerie WHERE id::text LIKE 'dc000000-%';
DELETE FROM sage_exports WHERE id::text LIKE 'dc000000-%';
DELETE FROM decaissements_af WHERE id::text LIKE 'dc000000-%';
DELETE FROM appels_fonds WHERE id::text LIKE 'dc000000-%';
DELETE FROM bons_commande WHERE id::text LIKE 'dc000000-%';
DELETE FROM demandes_proforma WHERE id::text LIKE 'dc000000-%';
DELETE FROM fournisseurs WHERE id::text LIKE 'dc000000-%';
DELETE FROM missions WHERE id::text LIKE 'dc000000-%';
DELETE FROM acquisitions WHERE id::text LIKE 'dc000000-%';
DELETE FROM activites WHERE id::text LIKE 'dc000000-%' AND parent_id IS NOT NULL;
DELETE FROM activites WHERE id::text LIKE 'dc000000-%';
DELETE FROM lignes_budget_projet WHERE id::text LIKE 'dc000000-%';
DELETE FROM user_roles WHERE user_id::text LIKE 'dc000000-%';
DELETE FROM users WHERE id::text LIKE 'dc000000-%';
UPDATE parametres_financiers SET valeur = '', updated_at = now() WHERE cle = 'sage_compte_tranches';

-- Trésorerie (2026-12-15_tresorerie_demo.sql, 2026-12-18_tresorerie_mouvements_demo.sql) : relevés et
-- mouvements partent avec leur compte (ON DELETE CASCADE). En premier : les mouvements pointent vers
-- les appels de fonds et les décaissements supprimés ensuite.
DELETE FROM comptes_tresorerie WHERE nom_court LIKE '[Démo]%';
DELETE FROM appels_fonds WHERE numero LIKE 'AF-DEMO-%';
-- Conventions [Démo] : leurs décaissements partent avec elles (ON DELETE CASCADE).
DELETE FROM financements WHERE reference_convention LIKE '[Démo]%';

-- Avances (2026-12-16_avances_demo.sql) : étapes du moteur des justificatifs, puis les avances
-- (justificatifs et pièces partent avec leur avance, ON DELETE CASCADE).
DELETE FROM etape_demande e USING justifications_avance j, avances av
WHERE e.type_demande = 'JUSTIFICATIF' AND e.demande_id = j.id AND j.avance_id = av.id AND av.motif LIKE '[Démo]%';
DELETE FROM avances WHERE motif LIKE '[Démo]%';

-- Ressources humaines (2026-12-20_rh_raf_demo.sql) : avant les employés [Démo] ci-dessous.
-- Étapes du moteur et congés [Démo], campagne 2026 et ses évaluations, affectations des 6 projets [Démo],
-- soldes des fiches [Démo], puis les 4 projets ajoutés (leurs conventions partent avec « financements [Démo] »).
DELETE FROM etape_demande WHERE type_demande = 'CONGE'
  AND demande_id IN (SELECT id FROM demandes_conge WHERE motif LIKE '[Démo]%');
DELETE FROM demandes_conge WHERE motif LIKE '[Démo]%';
DELETE FROM evaluations WHERE campagne_id = 'd0000000-0000-4000-8000-000000000230';
DELETE FROM campagnes_evaluation WHERE id = 'd0000000-0000-4000-8000-000000000230';
DELETE FROM equipe_projet_employes WHERE projet_id IN (
  'd0000000-0000-4000-8000-000000000001','d0000000-0000-4000-8000-000000000002',
  'd0000000-0000-4000-8000-000000000221','d0000000-0000-4000-8000-000000000222',
  'd0000000-0000-4000-8000-000000000223','d0000000-0000-4000-8000-000000000224');
DELETE FROM soldes_conges WHERE employe_id IN (SELECT id FROM employes WHERE nom LIKE '[Démo]%');
DELETE FROM projets WHERE id IN (
  'd0000000-0000-4000-8000-000000000221','d0000000-0000-4000-8000-000000000222',
  'd0000000-0000-4000-8000-000000000223','d0000000-0000-4000-8000-000000000224');

-- Présences (2026-12-21_presences_demo.sql) : avant les employés [Démo] ci-dessous. Historique et
-- pointages des employés [Démo], puis la mission [Démo] du Superviseur 3 (la permission du 24/11 part
-- avec « demandes_conge [Démo] » ci-dessus). Le compteur des numéros OM n'est pas remis à zéro.
-- Justificatifs de présence (2026-12-11_justificatifs_presence.sql) : étapes du circuit PRESENCE
-- et justificatifs des employés [Démo] (les documents déposés restent dans le stockage).
DELETE FROM etape_demande WHERE type_demande = 'PRESENCE' AND demande_id IN (
  SELECT j.id FROM justificatifs_presence j JOIN employes e ON e.id = j.employe_id WHERE e.nom LIKE '[Démo]%');
DELETE FROM justificatifs_presence WHERE employe_id IN (SELECT id FROM employes WHERE nom LIKE '[Démo]%');
DELETE FROM pointages_historique WHERE pointage_id IN (
  SELECT p.id FROM pointages p JOIN employes e ON e.id = p.employe_id WHERE e.nom LIKE '[Démo]%');
DELETE FROM pointages WHERE employe_id IN (SELECT id FROM employes WHERE nom LIKE '[Démo]%');
DELETE FROM mission_participants WHERE mission_id IN (SELECT id FROM missions WHERE motif LIKE '[Démo]%');
DELETE FROM missions WHERE motif LIKE '[Démo]%';

-- Plan de trésorerie (2026-12-19_plan_tresorerie_demo.sql) : les conventions AEXCID et GVA partent
-- avec « financements [Démo] » ci-dessus. Sous-activités (leurs lignes partent en cascade), contrats
-- et employés [Démo], prévisions de fonctionnement des 3 mois de démo.
DELETE FROM activites WHERE id IN (
  'd0000000-0000-4000-8000-0000000000c9','d0000000-0000-4000-8000-0000000000ca','d0000000-0000-4000-8000-0000000000cb',
  'd0000000-0000-4000-8000-0000000000cc','d0000000-0000-4000-8000-0000000000cd');
DELETE FROM contrats WHERE employe_id IN (SELECT id FROM employes WHERE nom LIKE '[Démo]%');
DELETE FROM employes WHERE nom LIKE '[Démo]%';
-- Comptes [Démo] inactifs des présences (2026-12-11_justificatifs_presence.sql), après leurs fiches.
DELETE FROM users WHERE email LIKE 'demo-presence-%@demo.invalid';
DELETE FROM previsions_fonctionnement WHERE mois IN (DATE '2026-12-01', DATE '2027-01-01', DATE '2027-02-01');

COMMIT;
