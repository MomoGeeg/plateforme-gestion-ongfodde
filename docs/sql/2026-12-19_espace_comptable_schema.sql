-- Espace Comptabilité · étape 1 · schéma (proposition, NON exécuté).
-- Principe : la plateforme gère les opérations (appels de fonds, décaissements, achats, trésorerie)
-- et produit un export vers Sage. Pas de plan comptable ni de journal en partie double.
--
-- Réutilisé tel quel : comptes_tresorerie, releves_tresorerie, mouvements_tresorerie (tables de la
-- trésorerie RAF), parametres_financiers, compteurs_references, circuit_validation / etape_demande
-- (circuit APPEL_DE_FONDS déjà paramétré : RAF ordre 1, RP ordre 2), fournisseurs absents.
--
-- Écarts avec la demande, à valider :
--   1. « decaissements » existe déjà : ce sont les tranches versées par les bailleurs (financement_id,
--      ATTENDU / RECU), utilisées par le plan de trésorerie et par mouvements_tresorerie.tranche_id.
--      Les paiements des lignes d'appel de fonds vont donc dans une nouvelle table decaissements_af.
--   2. « appels_fonds » existe déjà (6 lignes [Démo] AF-DEMO-xx, un appel = un projet, statuts
--      BROUILLON / SOUMIS / VALIDE / REJETE / ANNULE, lu par le plan de trésorerie). Elle est étendue
--      (compte, exercice, préparateur, statuts du circuit) plutôt que recréée ; les anciennes colonnes
--      restent pour les lignes existantes.
--   3. Lignes budgétaires : l'imputation « ChildFund FY27 · Parrainage · 4.13 » correspond à
--      lignes_budget_projet (projet, convention, code, intitulé, montant), aujourd'hui vide.
--      lignes_budgetaires (6 lignes EQU, ACT… par allocation annuelle) n'a ni convention ni code de ce type.
--   4. Le rôle existant est ROLE_COMPTABLE (pas COMPTA).
-- Validé le 19/12/2026 : points 1 à 3 ci-dessus ; le bon de commande garde le circuit existant
-- (ACHAT, phase BON_COMMANDE : vérification RAF puis Directeur exécutif) ; il est « Émis » une fois
-- les deux étapes validées (statut EN_VALIDATION avant).

begin;

-- ---------------------------------------------------------------------------------------------
-- A. Comptes de trésorerie : numérotation des appels de fonds et journal Sage
-- ---------------------------------------------------------------------------------------------
alter table comptes_tresorerie
  add column if not exists prefixe_numero varchar(40),            -- « ChildFund », « AECID », « Principal »
  add column if not exists format_exercice varchar(10) not null default 'ANNEE'
      check (format_exercice in ('ANNEE', 'FY')),                  -- « 2026 » ou « FY27 »
  add column if not exists mois_debut_exercice smallint not null default 1
      check (mois_debut_exercice between 1 and 12),                -- FY : mois de début (à confirmer par bailleur)
  add column if not exists code_journal_sage varchar(10);          -- BQ1, BQ2, BQ3, CA1

-- ---------------------------------------------------------------------------------------------
-- B. Conventions et lignes budgétaires : libellé court, analytique, compte Sage
-- ---------------------------------------------------------------------------------------------
alter table financements
  add column if not exists libelle_court varchar(40),              -- « ChildFund FY27 »
  add column if not exists code_analytique varchar(20);            -- « CF FY27 »
alter table projets
  add column if not exists code_analytique varchar(20);            -- « AC », « ID », « FtF »
alter table lignes_budget_projet
  add column if not exists rubrique varchar(80),                   -- « Parrainage », « Program Support »
  add column if not exists compte_sage varchar(20);                -- correspondance ligne → compte Sage

-- Imputation des demandes qui peuvent entrer dans un appel de fonds.
alter table activites    add column if not exists ligne_budget_id uuid references lignes_budget_projet(id);
alter table missions     add column if not exists ligne_budget_id uuid references lignes_budget_projet(id);
alter table acquisitions add column if not exists ligne_budget_id uuid references lignes_budget_projet(id);
alter table acquisitions add column if not exists reference varchar(20) unique;   -- ACH-NNNN

-- ---------------------------------------------------------------------------------------------
-- C. Appels de fonds (table existante étendue)
-- ---------------------------------------------------------------------------------------------
alter table appels_fonds
  add column if not exists compte_id uuid references comptes_tresorerie(id),
  add column if not exists exercice varchar(10),                   -- « FY27 » ou « 2026 »
  add column if not exists numero_ordre integer,                   -- 7 dans « ChildFund N°007-FY27 »
  add column if not exists date_appel date,
  add column if not exists prepare_par uuid references users(id),
  add column if not exists soumis_le timestamp,
  add column if not exists valide_le timestamp,
  add column if not exists motif_rejet text;
alter table appels_fonds alter column projet_id drop not null;
alter table appels_fonds alter column libelle drop not null;
alter table appels_fonds alter column date_decaissement_prevue drop not null;
alter table appels_fonds drop constraint if exists appels_fonds_montant_check;
alter table appels_fonds add constraint appels_fonds_montant_check check (montant >= 0);
alter table appels_fonds drop constraint if exists appels_fonds_statut_check;
alter table appels_fonds add constraint appels_fonds_statut_check check (statut in (
  'BROUILLON', 'VALIDATION_RAF', 'VALIDATION_RP', 'VALIDE', 'DECAISSE_PARTIEL', 'DECAISSE', 'REJETE',
  'SOUMIS', 'ANNULE'));                                             -- SOUMIS, ANNULE : anciennes lignes
-- Numéro unique et séquentiel par compte et par exercice (le numéro texte reste UNIQUE).
create unique index if not exists appels_fonds_ordre_par_compte
  on appels_fonds (compte_id, exercice, numero_ordre) where compte_id is not null;

create table if not exists lignes_appel_fonds (
  id uuid primary key default gen_random_uuid(),
  appel_fonds_id uuid not null references appels_fonds(id) on delete cascade,
  ordre integer not null,
  origine varchar(20) not null check (origine in ('SOUS_ACTIVITE', 'MISSION', 'ACHAT', 'FACTURE')),
  origine_id uuid not null,                                         -- activites, missions, acquisitions, bons_commande
  objet varchar(255) not null,
  beneficiaire varchar(255),
  ligne_budget_id uuid references lignes_budget_projet(id),
  solde_budget_avant numeric(15, 2),                                -- figé à la création
  montant numeric(15, 2) not null check (montant > 0),
  mode_decaissement varchar(10) not null default 'ESPECES' check (mode_decaissement in ('ESPECES', 'CHEQUE', 'VIREMENT')),
  created_at timestamp not null default now(),
  updated_at timestamp,
  is_deleted boolean not null default false                         -- ligne retirée, ou appel rejeté
);
create index if not exists lignes_appel_fonds_appel on lignes_appel_fonds (appel_fonds_id);
-- Une demande validée n'entre que dans un appel de fonds à la fois.
create unique index if not exists lignes_appel_fonds_une_fois
  on lignes_appel_fonds (origine, origine_id) where is_deleted = false;

-- ---------------------------------------------------------------------------------------------
-- D. Paiements des lignes d'appel de fonds (decaissements_af, voir écart 1)
-- ---------------------------------------------------------------------------------------------
create table if not exists decaissements_af (
  id uuid primary key default gen_random_uuid(),
  ligne_appel_fonds_id uuid not null unique references lignes_appel_fonds(id),
  compte_id uuid not null references comptes_tresorerie(id),
  date_paiement date not null,
  mode varchar(10) not null check (mode in ('ESPECES', 'CHEQUE', 'VIREMENT')),
  reference varchar(80),                                            -- n° de décharge, de chèque ou de virement
  piece_chemin text,
  piece_nom varchar(255),
  paye_par uuid references users(id),
  date_limite_justification date not null,                          -- date de paiement + delai_justification_jours
  statut varchar(10) not null default 'PAYE' check (statut in ('PAYE', 'JUSTIFIE')),
  date_justification date,
  justifie_par uuid references users(id),
  created_at timestamp not null default now(),
  updated_at timestamp,
  check (statut = 'PAYE' or date_justification is not null)
);

-- ---------------------------------------------------------------------------------------------
-- E. Mouvements de trésorerie (table RAF existante étendue)
-- ---------------------------------------------------------------------------------------------
create table if not exists sage_exports (
  id uuid primary key default gen_random_uuid(),
  periode date not null,                                            -- 1er jour du mois exporté
  date_export timestamp not null default now(),
  auteur_id uuid references users(id),
  fichier_chemin text,
  fichier_nom varchar(255),
  nb_operations integer not null default 0,
  montant_total numeric(15, 2) not null default 0
);

alter table mouvements_tresorerie
  add column if not exists origine varchar(20) check (origine in (
      'APPEL_FONDS', 'VIREMENT', 'TRANCHE', 'CHARGES_SOCIALES', 'FRAIS_BANCAIRES', 'AUTRE')),
  add column if not exists decaissement_af_id uuid references decaissements_af(id),
  add column if not exists ligne_budget_id uuid references lignes_budget_projet(id),
  add column if not exists reference varchar(80),
  add column if not exists motif varchar(80),                       -- virements : approvisionnement de la caisse…
  add column if not exists piece_chemin text,
  add column if not exists piece_nom varchar(255),
  add column if not exists pointe boolean not null default false,
  add column if not exists releve_id uuid references releves_tresorerie(id),   -- rapprochement qui l'a pointé
  add column if not exists export_sage_id uuid references sage_exports(id);    -- une seule exportation
-- Origine des mouvements existants, déduite de leurs liens.
update mouvements_tresorerie set origine = case
  when appel_fonds_id is not null then 'APPEL_FONDS'
  when mouvement_lie_id is not null then 'VIREMENT'
  when tranche_id is not null then 'TRANCHE'
  else 'AUTRE' end
where origine is null;

-- ---------------------------------------------------------------------------------------------
-- F. Rapprochement : opérations du relevé absentes de la plateforme
-- ---------------------------------------------------------------------------------------------
create table if not exists releve_operations (
  id uuid primary key default gen_random_uuid(),
  releve_id uuid not null references releves_tresorerie(id) on delete cascade,
  libelle varchar(255) not null,
  date_operation date not null,
  montant numeric(15, 2) not null check (montant > 0),
  sens varchar(10) not null check (sens in ('ENTREE', 'SORTIE')),
  mouvement_id uuid references mouvements_tresorerie(id),           -- rempli par « Enregistrer »
  created_at timestamp not null default now()
);

-- ---------------------------------------------------------------------------------------------
-- G. Achats : fournisseurs, pro forma, offres, bons de commande
-- ---------------------------------------------------------------------------------------------
create table if not exists fournisseurs (
  id uuid primary key default gen_random_uuid(),
  nom varchar(200) not null,
  adresse varchar(255),
  telephone varchar(40),
  rc varchar(60),
  ninea varchar(60),
  created_at timestamp not null default now(),
  is_deleted boolean not null default false
);

create table if not exists demandes_proforma (
  id uuid primary key default gen_random_uuid(),
  numero varchar(20) not null unique,                               -- PF-AAAA-NNN
  objet varchar(255) not null,
  demandeur_id uuid references users(id),
  projet_id uuid references projets(id),
  ligne_budget_id uuid references lignes_budget_projet(id),
  acquisition_id uuid references acquisitions(id),                  -- demande d'achat d'origine, si elle existe
  date_limite date,
  statut varchar(12) not null default 'A_ENVOYER' check (statut in ('A_ENVOYER', 'EN_COURS', 'A_COMPARER', 'BC_EMIS')),
  motif_choix text,                                                 -- obligatoire si l'offre retenue n'est pas la moins chère
  created_at timestamp not null default now(),
  created_by uuid references users(id),
  updated_at timestamp,
  is_deleted boolean not null default false
);

create table if not exists proforma_articles (
  id uuid primary key default gen_random_uuid(),
  proforma_id uuid not null references demandes_proforma(id) on delete cascade,
  ordre integer not null,
  designation varchar(255) not null,
  unite varchar(40),
  quantite numeric(12, 2) not null check (quantite > 0)
);

-- Une ligne par fournisseur consulté ; date_reception vide tant que l'offre n'est pas reçue
-- (« Offres reçues 2 / 3 » = reçues / consultés).
create table if not exists proforma_offres (
  id uuid primary key default gen_random_uuid(),
  proforma_id uuid not null references demandes_proforma(id) on delete cascade,
  fournisseur_id uuid not null references fournisseurs(id),
  date_reception date,
  montant_ttc numeric(15, 2) check (montant_ttc is null or montant_ttc > 0),
  delai_jours integer,
  piece_chemin text,
  piece_nom varchar(255),
  retenue boolean not null default false,
  created_at timestamp not null default now(),
  unique (proforma_id, fournisseur_id)
);
create unique index if not exists proforma_offres_une_retenue on proforma_offres (proforma_id) where retenue;

create table if not exists bons_commande (
  id uuid primary key default gen_random_uuid(),
  numero varchar(20) not null unique,                               -- BC-AAAA-NNN
  reference_bailleur varchar(80),                                   -- « FODDE – ChildFund N°002/FY27 »
  fournisseur_id uuid not null references fournisseurs(id),
  proforma_id uuid references demandes_proforma(id),
  offre_id uuid references proforma_offres(id),
  projet_id uuid references projets(id),
  ligne_budget_id uuid references lignes_budget_projet(id),
  compte_id uuid references comptes_tresorerie(id),
  total_ttc numeric(15, 2) not null check (total_ttc > 0),
  date_emission date,                                               -- fin du circuit (RAF puis Directeur exécutif)
  signe_par uuid references users(id),                              -- Directeur exécutif qui a validé le bon
  date_livraison_prevue date,
  lieu_livraison varchar(255),
  modalites_paiement varchar(255),
  statut varchar(14) not null default 'EN_VALIDATION'
      check (statut in ('EN_VALIDATION', 'EMIS', 'LIVRE', 'FACTURE', 'PAYE')),
  date_livraison date,
  bon_signe_chemin text,
  bon_livraison_chemin text,
  facture_numero varchar(60),
  facture_date date,
  facture_chemin text,
  created_at timestamp not null default now(),
  created_by uuid references users(id),
  updated_at timestamp,
  is_deleted boolean not null default false,
  check (statut = 'EN_VALIDATION' or date_emission is not null)
);

create table if not exists bon_commande_articles (
  id uuid primary key default gen_random_uuid(),
  bon_commande_id uuid not null references bons_commande(id) on delete cascade,
  ordre integer not null,
  designation varchar(255) not null,
  unite varchar(40),
  quantite numeric(12, 2) not null check (quantite > 0),
  prix_unitaire numeric(15, 2) not null check (prix_unitaire >= 0),
  prix_total numeric(15, 2) generated always as (quantite * prix_unitaire) stored
);

-- ---------------------------------------------------------------------------------------------
-- H. Paramètres (aucune valeur codée en dur dans le code)
-- ---------------------------------------------------------------------------------------------
insert into parametres_financiers (cle, valeur, libelle, updated_at) values
  ('delai_justification_jours', '14', 'Délai de justification d''un décaissement (jours)', now()),
  ('delai_alerte_demande_jours', '3', 'Demande validée en attente d''appel de fonds : alerte après (jours)', now()),
  ('seuil_solde_budget_pct', '20', 'Solde de ligne budgétaire signalé en dessous de (%)', now()),
  ('sage_compte_tranches', '', 'Compte Sage des tranches reçues des bailleurs', now()),
  ('sage_compte_virements', '', 'Compte Sage des virements internes', now())
on conflict (cle) do nothing;

commit;
