-- Fiche de pilotage des programmes : tables de suivi (avancement, résultats, tranches, rapports bailleurs).
-- Appliqué en production le 2026-12-03. Les données [Démo] ne concernent que les programmes de démonstration.

create table if not exists programme_avancement_mensuel (
  id uuid primary key default gen_random_uuid(),
  programme_id uuid not null references programmes(id) on delete cascade,
  mois date not null,
  avancement_reel numeric(6,2) not null,
  avancement_attendu numeric(6,2) not null,
  unique (programme_id, mois)
);

create table if not exists programme_resultats (
  id uuid primary key default gen_random_uuid(),
  programme_id uuid not null references programmes(id) on delete cascade,
  objectif_ordre integer not null,
  libelle varchar(300) not null,
  unite varchar(50),
  cible numeric(18,2) not null,
  atteint numeric(18,2) not null default 0,
  verifie_se boolean not null default false
);

create table if not exists programme_tranches (
  id uuid primary key default gen_random_uuid(),
  programme_id uuid not null references programmes(id) on delete cascade,
  bailleur_id uuid references bailleurs(id),
  numero integer not null,
  montant numeric(18,2) not null,
  date_prevue date not null,
  recue boolean not null default false
);

create table if not exists programme_rapports_bailleur (
  id uuid primary key default gen_random_uuid(),
  programme_id uuid not null references programmes(id) on delete cascade,
  bailleur_id uuid references bailleurs(id),
  libelle varchar(200) not null,
  echeance date not null,
  statut varchar(20) not null default 'A_PRODUIRE' check (statut in ('A_PRODUIRE','DEPOSE','TRANSMIS'))
);

-- Données de démonstration (programmes [Démo] uniquement) : voir la migration pilotage_programme_demo.
-- Avancement 2026 : PRG-2024-001 réel = 80 % de l'attendu ; PRG-2024-002 réel = 70 % de l'attendu.
-- Résultats : 3 par programme sur les 2 objectifs. Tranches : 2 par bailleur (50 % chacune).
-- Rapports : 3 (dont un à produire avant le 2026-12-20).
