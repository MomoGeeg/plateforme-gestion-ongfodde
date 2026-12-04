-- Lignes budgétaires et dépenses par projet : données de démonstration + règle de cohérence.
-- NON APPLIQUÉ : à valider avant exécution en production.
--
-- Modèle existant : budgets_annuels (exercice) -> allocations_projets (projet) -> lignes_budgetaires.
-- Les dépenses (depenses) pointent vers une ligne.
--
-- Règle de cohérence (ajoutée sur lignes_budgetaires) :
--   montant_depense <= montant_engage <= montant_prevu
-- L'engagé comprend le dépensé. Une dépense ne peut donc pas dépasser le reste de sa ligne
-- (prévu - engagé) : la contrainte le refuse en base, l'application doit le contrôler avant.
--
-- Données de démonstration : budget 2026 [Démo], une allocation pour le projet 1 [Démo],
-- six lignes (totaux de la maquette : 377,0 M prévu, 170,1 M engagé, 143,3 M dépensé),
-- et une dépense validée par ligne, dont le montant égale le dépensé de la ligne.
-- L'exercice 2026 est occupé par le budget [Démo] (exercice unique) : le budget réel
-- de 2026 ne pourra être créé qu'après suppression de ce budget démo.

with b as (
  insert into budgets_annuels (id, exercice, intitule, montant_total, devise, date_vote, statut,
    saisi_par_id, created_at, updated_at, is_deleted)
  values (gen_random_uuid(), 2026, '[Démo] Budget 2026', 377000000, 'XOF', date '2025-12-15', 'VALIDE',
    '9b2e8eaa-7252-4878-b1dd-b8f43529fb18', now(), now(), false)
  returning id
), a as (
  insert into allocations_projets (id, budget_annuel_id, projet_id, montant_alloue, statut,
    soumis_par_id, valide_par_id, date_validation, created_at, updated_at, is_deleted)
  select gen_random_uuid(), b.id, 'd0000000-0000-4000-8000-000000000001', 377000000, 'VALIDEE',
    '9b2e8eaa-7252-4878-b1dd-b8f43529fb18', '9b2e8eaa-7252-4878-b1dd-b8f43529fb18', date '2025-12-20',
    now(), now(), false
  from b
  returning id
), l as (
  insert into lignes_budgetaires (id, allocation_projet_id, code, intitule, categorie, montant_prevu,
    montant_engage, montant_depense, est_gelee, created_at, updated_at, is_deleted)
  select gen_random_uuid(), a.id, v.code, v.intitule, v.categorie, v.prevu, v.engage, v.depense,
    false, now(), now(), false
  from a, (values
    ('PER', 'Personnel', 'Salaires', 72000000, 30100000, 26500000),
    ('CMP', 'Centre de compostage', 'Achats', 180000000, 70000000, 58200000),
    ('EQU', 'Équipements', 'Achats', 52000000, 31400000, 22800000),
    ('ACT', 'Activités terrain', 'Activités', 38000000, 21300000, 19600000),
    ('FON', 'Fonctionnement', 'Fonctionnement', 10300000, 6900000, 6000000),
    ('FRG', 'Frais de gestion', 'Frais', 24700000, 10400000, 10200000)
  ) as v(code, intitule, categorie, prevu, engage, depense)
  returning id, code, montant_depense
)
insert into depenses (id, numero_piece, ligne_budgetaire_id, projet_id, libelle, montant, devise,
  mode_paiement, beneficiaire, date_depense, statut, saisie_par, verifie_par, valide_par,
  created_at, updated_at, is_deleted)
select gen_random_uuid(), 'DEMO-DEP-' || l.code, l.id, 'd0000000-0000-4000-8000-000000000001',
  'Dépenses [Démo] : ' || l.code, l.montant_depense, 'XOF', 'VIREMENT', '[Démo] Fournisseur',
  date '2026-10-31', 'VALIDEE', '9b2e8eaa-7252-4878-b1dd-b8f43529fb18',
  '9b2e8eaa-7252-4878-b1dd-b8f43529fb18', '9b2e8eaa-7252-4878-b1dd-b8f43529fb18',
  now(), now(), false
from l;

alter table lignes_budgetaires
  add constraint lignes_budget_coherent
  check (montant_depense >= 0 and montant_depense <= montant_engage and montant_engage <= montant_prevu);
