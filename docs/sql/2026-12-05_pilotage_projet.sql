-- Pilotage des projets : courbe mensuelle + données de démonstration [Démo].
-- Appliqué en production le 2026-12-05 (migration pilotage_projet_demo), vérifié : 2 projets, 70 lignes mensuelles, 32 sous-activités, 3 indicateurs.
--
-- Pourquoi la table projet_avancement_mensuel :
--   La fiche projet affiche une courbe d'avancement réel et attendu, mois par mois.
--   Le programme a sa table (programme_avancement_mensuel), mais le projet n'en a pas.
--   Même structure, clé projet_id : le même graphique et le même calcul servent aux deux fiches.
--
-- Ce que ce script NE FAIT PAS, et pourquoi :
--   - Budget par ligne (tableau « Budget » de la fiche) : il faut une allocation de projet
--     avec ses lignes budgétaires, et des dépenses VALIDEE pour le montant dépensé.
--     Sans cela, le tableau reste vide. Chantier séparé.
--   - « 3 sous-activités à valider » : la table activites n'a pas de statut de validation
--     (statut_activite ne couvre que l'exécution). Il faut une colonne ou un statut à créer.
--   - « Dernière mesure vérifiée par le S&E » : les mesures n'existent qu'au niveau des
--     périmètres (mesures_perimetre). Il faut une source de mesures au niveau du projet.
--   - Bénéficiaires par localité : pas de table des localités. Le lieu d'une activité
--     est un texte libre ; le regroupement se fera sur ce texte.
--   - Tranches et rapports bailleurs du projet : lus dans les tables du programme auquel
--     le projet appartient ; rien à créer ici.
--   - Proposer un réaménagement : fonction absente (ni en base ni dans l'API).
--
-- Ne touche pas aux projets réels PROJ-2024-001 à 010.


create table if not exists projet_avancement_mensuel (
  id uuid primary key default gen_random_uuid(),
  projet_id uuid not null references projets(id) on delete cascade,
  mois date not null,
  avancement_reel numeric(6,2) not null,
  avancement_attendu numeric(6,2) not null,
  unique (projet_id, mois)
);

-- Deux projets [Démo] rattachés aux programmes [Démo]
insert into projets (id, code, titre, description, zone_geographique, date_debut, date_fin,
  budget_total, devise, statut, responsable_id, programme_id, created_at, updated_at, is_deleted)
values
  ('d0000000-0000-4000-8000-000000000001', 'PROJ-DEMO-001',
   '[Démo] Innovation dans l''utilisation de la fraction organique des déchets des marchés à Kolda',
   'Projet de démonstration de la fiche projet.', 'Kolda', '2024-02-01', '2027-12-31', 377000000, 'XOF',
   'ACTIF', '9b2e8eaa-7252-4878-b1dd-b8f43529fb18',
   (select id from programmes where code = 'PRG-2024-001'), now(), now(), false),
  ('d0000000-0000-4000-8000-000000000002', 'PROJ-DEMO-002',
   '[Démo] Faciliter le leadership des femmes dans la transition écologique',
   'Projet de démonstration, en bonne voie.', 'Kolda', '2024-02-01', '2027-12-31', 210000000, 'XOF',
   'ACTIF', '9b2e8eaa-7252-4878-b1dd-b8f43529fb18',
   (select id from programmes where code = 'PRG-2024-002'), now(), now(), false);

-- Courbe mensuelle, de février 2024 à décembre 2026 (35 mois)
-- Projet 1 : réel 13 %, attendu 55 %. Projet 2 : réel 48 %, attendu 50 %.
insert into projet_avancement_mensuel (projet_id, mois, avancement_reel, avancement_attendu)
select 'd0000000-0000-4000-8000-000000000001', (date '2024-02-01' + (i || ' month')::interval)::date,
       round((13.0 * (i + 1) / 35.0)::numeric, 2), round((55.0 * (i + 1) / 35.0)::numeric, 2)
from generate_series(0, 34) i;

insert into projet_avancement_mensuel (projet_id, mois, avancement_reel, avancement_attendu)
select 'd0000000-0000-4000-8000-000000000002', (date '2024-02-01' + (i || ' month')::interval)::date,
       round((48.0 * (i + 1) / 35.0)::numeric, 2), round((50.0 * (i + 1) / 35.0)::numeric, 2)
from generate_series(0, 34) i;

-- 32 sous-activités pour le projet 1 : 14 réalisées (760 participants), 11 planifiées, 7 en cours
insert into activites (id, projet_id, titre, description, responsable_id, date_prevu_debut, date_prevu_fin,
  date_reel_debut, date_reel_fin, budget_alloue, taux_avancement, statut, type_activite,
  participants, participants_femmes, participants_prevus, lieu, created_at, updated_at, is_deleted)
select gen_random_uuid(), 'd0000000-0000-4000-8000-000000000001',
  'Sous-activité [Démo] n°' || g, null, '9b2e8eaa-7252-4878-b1dd-b8f43529fb18',
  case when g <= 14 then date '2026-03-01' + (g * 6) when g <= 25 then date '2026-12-05' + ((g - 15) * 2)
       else date '2027-02-01' + (g - 26) * 7 end,
  case when g <= 14 then date '2026-03-01' + (g * 6) + 5 when g <= 25 then date '2026-12-05' + ((g - 15) * 2) + 4
       else date '2027-02-01' + (g - 26) * 7 + 6 end,
  case when g <= 14 then date '2026-03-01' + (g * 6) else null end,
  case when g <= 14 then date '2026-03-01' + (g * 6) + 5 else null end,
  1000000, case when g <= 14 then 100 when g <= 21 then 40 else 0 end,
  case when g <= 14 then 'REALISEE' when g <= 21 then 'EN_COURS' else 'PLANIFIEE' end,
  'ACTIVITE',
  case when g = 1 then 58 when g <= 14 then 54 else null end,
  case when g = 1 then 44 when g <= 14 then 42 else null end,
  30,
  case g % 3 when 0 then 'Marché central de Kolda' when 1 then 'Marché de Dabo' else 'Marché de Saré Bidji' end,
  now(), now(), false
from generate_series(1, 32) g;

-- Indicateurs du projet 1
insert into indicateurs (id, code, libelle, unite_mesure, unite, type, niveau, valeur_baseline, valeur_cible,
  valeur_atteinte, frequence_collecte, projet_id, created_at, updated_at, is_deleted)
values
  (gen_random_uuid(), 'PRJ-DEMO-IND-01', 'Marchés avec collecte organisée', 'marchés', 'marchés',
   'QUANTITATIF', 'PRODUIT', 0, 7, 0, 'MENSUELLE', 'd0000000-0000-4000-8000-000000000001', now(), now(), false),
  (gen_random_uuid(), 'PRJ-DEMO-IND-02', 'Personnes sensibilisées dans les marchés', 'personnes', 'personnes',
   'QUANTITATIF', 'PRODUIT', 0, 1500, 760, 'MENSUELLE', 'd0000000-0000-4000-8000-000000000001', now(), now(), false),
  (gen_random_uuid(), 'PRJ-DEMO-IND-03', 'Avancement des travaux du centre de compostage', '%', '%',
   'QUANTITATIF', 'PRODUIT', 0, 100, 15, 'TRIMESTRIELLE', 'd0000000-0000-4000-8000-000000000001', now(), now(), false);
