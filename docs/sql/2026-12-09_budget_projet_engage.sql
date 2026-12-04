-- Budget par projet : engagé = dépenses en cours seulement (règle du déclencheur existant).
-- Appliqué en production le 2026-12-09 (migration budget_projet_engage), après accord. Vérifié : 6 lignes, reste PER 41,9 M, contrainte ajoutée.
--
-- Déjà en base (trigger trg_update_ligne_budgetaire) :
--   montant_engage  = somme des dépenses SOUMISE, VERIFIEE, EN_APPROBATION_SE
--   montant_depense = somme des dépenses VALIDEE
-- Donc reste disponible = montant_prevu - montant_engage - montant_depense.
--
-- Ce script :
--   1. ajoute, pour les lignes démo, les dépenses en cours (SOUMISE) qui donnent l'engagé ;
--   2. ajoute la contrainte : engagé + dépensé <= prévu. Une dépense qui dépasse le reste
--      est alors refusée par la base (le déclencheur ne peut pas mettre la ligne au-delà).
--
-- Valeurs démo : engagé en cours = engagé de la maquette - dépensé
--   (PER 3,6 ; CMP 11,8 ; EQU 8,6 ; ACT 1,7 ; FON 0,9 ; FRG 0,2 ; total 26,8 M).
-- Reste : PER 41,9 M, comme dans la maquette.

insert into depenses (id, numero_piece, ligne_budgetaire_id, projet_id, libelle, montant, devise,
  mode_paiement, beneficiaire, date_depense, statut, saisie_par, created_at, updated_at, is_deleted)
select gen_random_uuid(), 'DEMO-ENC-' || l.code, l.id, 'd0000000-0000-4000-8000-000000000001',
  'Engagement [Démo] : ' || l.code, v.montant, 'XOF', 'VIREMENT', '[Démo] Fournisseur',
  date '2026-11-30', 'SOUMISE', '9b2e8eaa-7252-4878-b1dd-b8f43529fb18', now(), now(), false
from lignes_budgetaires l
join (values
  ('PER', 3600000), ('CMP', 11800000), ('EQU', 8600000),
  ('ACT', 1700000), ('FON', 900000), ('FRG', 200000)
) as v(code, montant) on v.code = l.code
join allocations_projets a on a.id = l.allocation_projet_id
where a.projet_id = 'd0000000-0000-4000-8000-000000000001';

alter table lignes_budgetaires
  add constraint lignes_budget_coherent
  check (montant_depense >= 0 and montant_engage >= 0
         and montant_engage + montant_depense <= montant_prevu);
