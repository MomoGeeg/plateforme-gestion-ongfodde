-- Réaménagement budgétaire d'un projet : le RP propose un transfert entre lignes,
-- Appliqué en production le 2026-12-11 (migration reamenagement_budget), après accord. Vérifié : 2 tables créées, vides.
-- NON APPLIQUÉ : à valider avant exécution en production.
--
-- Circuit : PROPOSE (RP) -> VALIDE_RAF -> VALIDE_DE (appliqué aux lignes)
--           ou REJETE à chaque étape, avec motif.
--
-- Règles (contrôlées par l'application avant d'appliquer) :
--   - le total des lignes ne change pas : la somme des variations vaut 0 ;
--   - une ligne ne descend pas sous son engagé + dépensé ;
--   - rien n'est appliqué tant que le Directeur exécutif n'a pas validé.

create table if not exists reamenagements (
  id               uuid primary key default gen_random_uuid(),
  projet_id        uuid not null references projets(id),
  motif            text not null,
  statut           varchar(20) not null default 'PROPOSE'
                   check (statut in ('PROPOSE', 'VALIDE_RAF', 'VALIDE_DE', 'REJETE')),
  motif_rejet      text,
  propose_par      uuid references users(id),
  valide_raf_par   uuid references users(id),
  date_valide_raf  timestamp,
  valide_de_par    uuid references users(id),
  date_valide_de   timestamp,
  created_at       timestamp not null default now(),
  updated_at       timestamp,
  is_deleted       boolean not null default false
);

create table if not exists reamenagement_lignes (
  id                    uuid primary key default gen_random_uuid(),
  reamenagement_id      uuid not null references reamenagements(id) on delete cascade,
  ligne_budgetaire_id   uuid not null references lignes_budgetaires(id),
  variation             numeric(18,2) not null check (variation <> 0)
);

create index if not exists idx_reamenagements_projet on reamenagements(projet_id);
create index if not exists idx_reamenagement_lignes_ream on reamenagement_lignes(reamenagement_id);

-- Pas de données de démonstration : la fonction est nouvelle, aucune proposition n'existe.
