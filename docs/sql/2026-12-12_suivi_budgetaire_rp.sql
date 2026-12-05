-- Suivi budgétaire du RP (liste « Budgets des projets » et fiche budget d'un projet).
-- Appliqué en production le 2026-12-05 (migration suivi_budgetaire_rp).
--
-- 1. Reçu du bailleur : versements reçus au titre d'une convention de financement.
-- 2. Frais de gestion autorisés par la convention (pourcentage).
-- 3. Budget révisé d'une ligne = montant_prevu (initial) + montant_reamenage (réaménagements
--    validés par le Directeur exécutif). La règle de cohérence porte désormais sur le révisé.
-- 4. Circuit du réaménagement : SOUMIS (RP) -> VALIDE_RAF -> VALIDE_DE, ou RENVOYE avec motif.
--    Accord écrit du bailleur (fichier) exigé avant VALIDE_DE au-delà de 10 % de la ligne qui reçoit.
--    La table reamenagements était vide : le changement de statuts ne touche aucune donnée.

create table if not exists versements_bailleur (
  id              uuid primary key default gen_random_uuid(),
  financement_id  uuid not null references financements(id),
  montant         numeric(18,2) not null check (montant > 0),
  date_reception  date not null,
  reference       varchar(100),
  saisi_par       uuid references users(id),
  created_at      timestamp not null default now(),
  is_deleted      boolean not null default false
);
create index if not exists idx_versements_bailleur_fin on versements_bailleur(financement_id);

alter table financements
  add column if not exists taux_frais_gestion numeric(5,2)
  check (taux_frais_gestion is null or (taux_frais_gestion >= 0 and taux_frais_gestion <= 100));

alter table lignes_budgetaires
  add column if not exists montant_reamenage numeric(18,2) not null default 0;
alter table lignes_budgetaires drop constraint if exists lignes_budget_coherent;
alter table lignes_budgetaires
  add constraint lignes_budget_coherent
  check (montant_depense >= 0 and montant_engage >= 0
         and montant_prevu + montant_reamenage >= 0
         and montant_engage + montant_depense <= montant_prevu + montant_reamenage);

alter table reamenagements drop constraint if exists reamenagements_statut_check;
update reamenagements set statut = 'SOUMIS' where statut = 'PROPOSE';
update reamenagements set statut = 'RENVOYE' where statut = 'REJETE';
alter table reamenagements alter column statut set default 'SOUMIS';
alter table reamenagements
  add constraint reamenagements_statut_check
  check (statut in ('SOUMIS', 'VALIDE_RAF', 'VALIDE_DE', 'RENVOYE'));
alter table reamenagements
  add column if not exists renvoye_par            uuid references users(id),
  add column if not exists date_renvoi            timestamp,
  add column if not exists accord_bailleur_chemin varchar(500),
  add column if not exists accord_bailleur_nom    varchar(300);
