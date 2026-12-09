-- Nettoyage des données de démonstration [Démo].
-- Chaque chantier qui ajoute des données [Démo] ajoute ici la suppression correspondante.
-- Ne couvre pour l'instant que les données ajoutées depuis le 07/12/2026 ; les données [Démo]
-- plus anciennes (programmes, projets, budget 2026, sous-activités) ne sont pas encore listées.

BEGIN;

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

-- Plan de trésorerie (2026-12-19_plan_tresorerie_demo.sql) : les conventions AEXCID et GVA partent
-- avec « financements [Démo] » ci-dessus. Sous-activités (leurs lignes partent en cascade), contrats
-- et employés [Démo], prévisions de fonctionnement des 3 mois de démo.
DELETE FROM activites WHERE id IN (
  'd0000000-0000-4000-8000-0000000000c9','d0000000-0000-4000-8000-0000000000ca','d0000000-0000-4000-8000-0000000000cb',
  'd0000000-0000-4000-8000-0000000000cc','d0000000-0000-4000-8000-0000000000cd');
DELETE FROM contrats WHERE employe_id IN (SELECT id FROM employes WHERE nom LIKE '[Démo]%');
DELETE FROM employes WHERE nom LIKE '[Démo]%';
DELETE FROM previsions_fonctionnement WHERE mois IN (DATE '2026-12-01', DATE '2027-01-01', DATE '2027-02-01');

COMMIT;
