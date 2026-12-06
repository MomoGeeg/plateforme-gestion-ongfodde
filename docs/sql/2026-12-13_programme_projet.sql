-- Programme et projet (06/12/2026, décision de l'utilisateur) :
-- un programme n'a ni bailleur, ni convention, ni budget propre ; ce sont ses projets qui les portent.
-- Le budget d'un programme est la somme de ses projets. Chaque projet appartient à un programme.
-- Appliqué en production le 2026-12-06 (migration programme_projet).
--
-- Aucune donnée supprimée : programme_financements et programme_tranches restent en base mais ne
-- sont plus écrits ni lus pour le budget (les conventions des projets, table financements, font foi).

-- 1. Chaque projet appartient à un programme (aucun projet sans programme au moment du script).
alter table projets alter column programme_id set not null;
do $$ begin
  if not exists (select 1 from pg_constraint where conname = 'projets_programme_fk') then
    alter table projets add constraint projets_programme_fk foreign key (programme_id) references programmes(id);
  end if;
end $$;

-- 2. Statut « Suspendu » du programme (liste de la maquette : En préparation, En cours, Suspendu, Clôturé).
alter table programmes drop constraint if exists programmes_statut_check;
alter table programmes add constraint programmes_statut_check
  check (statut in ('BROUILLON', 'EN_VALIDATION', 'EN_COURS', 'SUSPENDU', 'CLOTURE'));

-- 3. Format de rapport de la convention du projet (Trimestriel, Semestriel, Annuel).
alter table financements add column if not exists format_rapport varchar(30);

-- 4. Localités bénéficiaires du projet.
create table if not exists projet_localites (
  projet_id uuid not null references projets(id),
  localite  varchar(200) not null,
  primary key (projet_id, localite)
);

-- 5. Indicateur rattaché à un objectif du projet (formulaire « Objectifs et indicateurs »).
alter table indicateurs add column if not exists objectif_id uuid references objectifs_specifiques(id);
