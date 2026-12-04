-- Sous-activités : code SA-NNNN, circuit de validation RP puis RAF, budget par rubrique.
-- Appliquée en production le 2026-12-04 (migration sous_activites_validation), après accord de l'utilisateur.
--
-- Hypothèse : une sous-activité est une ligne de activites dont parent_id n'est pas nul
-- (l'activité du projet est le parent). Les lignes sans parent_id restent des activités.
--
-- Circuit (maquette) : PLANIFIEE -> SOUMISE (à valider) -> VALIDEE_RP (chez la RAF)
--                      -> VALIDEE_RAF (validée), avec RENVOYEE (motif obligatoire).
--
-- Avant d'exécuter, vérifier les valeurs existantes :
--   select statut_validation, count(*) from activites group by 1;

-- 1. Code de référence SA-NNNN
create sequence if not exists seq_sous_activite start 1;

-- 2. Colonnes nécessaires à l'écran
alter table activites
  add column if not exists code varchar(12),
  add column if not exists cible_valeur integer,        -- cible chiffrée (la colonne cible est un texte libre)
  add column if not exists soumise_le timestamp,
  add column if not exists valide_rp_par uuid references users(id),
  add column if not exists date_valide_rp timestamp;

-- 3. Codes pour les sous-activités existantes
update activites
   set code = 'SA-' || lpad(nextval('seq_sous_activite')::text, 4, '0')
 where parent_id is not null and code is null;

create unique index if not exists ux_activites_code on activites(code) where code is not null;

-- 4. Statuts de validation (DEBLOQUEE_RAF est ramené à VALIDEE_RAF : à confirmer)

alter table activites drop constraint if exists activites_statut_validation_check;

update activites set statut_validation = 'VALIDEE_RAF' where statut_validation = 'DEBLOQUEE_RAF';
alter table activites add constraint activites_statut_validation_check
  check (statut_validation in ('PLANIFIEE', 'SOUMISE', 'VALIDEE_RP', 'VALIDEE_RAF', 'RENVOYEE'));

-- 5. Budget détaillé de la sous-activité (rubriques)
create table if not exists sous_activite_lignes (
  id            uuid primary key default gen_random_uuid(),
  activite_id   uuid not null references activites(id) on delete cascade,
  rubrique      varchar(200) not null,
  quantite      numeric(14,2) not null,
  unite         varchar(40),
  prix_unitaire numeric(18,2) not null,
  montant       numeric(18,2) not null,
  created_at    timestamp not null default now(),
  is_deleted    boolean not null default false,
  constraint sous_activite_lignes_montant_coherent check (montant = quantite * prix_unitaire)
);
create index if not exists idx_sous_activite_lignes_activite on sous_activite_lignes(activite_id);

-- Non inclus, chantiers séparés :
--   - depenses.activite_id (budget « Déjà engagé » et « Déjà programmé » réels)
--   - liens achat lié (acquisitions) et ordre de mission (missions)
--   - antenne de l'agent (aucune donnée aujourd'hui)
