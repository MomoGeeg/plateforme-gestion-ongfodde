-- Mesures des indicateurs au niveau du projet, avec vérification par le S&E.
-- Appliqué en production le 2026-12-06 (migration mesures_projet), après accord de l'utilisateur. Vérifié : 2 mesures vérifiées, 2 en attente.
--
-- Pourquoi : aujourd'hui les mesures n'existent que par périmètre (mesures_perimetre),
-- sans vérification. La fiche projet doit afficher la valeur atteinte (dernière mesure
-- vérifiée) et la date de cette mesure, et signaler les mesures en attente de vérification.
--
-- Règle : une mesure est SAISIE par le RP ou le chef de projet ; seule une mesure
-- VERIFIEE compte dans la valeur atteinte de l'indicateur.

create table if not exists mesures_projet (
  id              uuid primary key default gen_random_uuid(),
  projet_id       uuid not null references projets(id),
  indicateur_id   uuid not null references indicateurs(id),
  date_mesure     date not null,
  valeur          numeric(18,2) not null,
  statut          varchar(20) not null default 'SAISIE'
                  check (statut in ('SAISIE', 'VERIFIEE')),
  commentaire     text,
  saisi_par       uuid references users(id),
  verifie_par     uuid references users(id),
  date_verification timestamp,
  created_at      timestamp not null default now(),
  updated_at      timestamp,
  is_deleted      boolean not null default false,
  constraint mesures_projet_verifiee_complete
    check (statut = 'SAISIE' or (verifie_par is not null and date_verification is not null))
);
create index if not exists idx_mesures_projet_projet on mesures_projet(projet_id);
create index if not exists idx_mesures_projet_indicateur on mesures_projet(indicateur_id);

-- Données de démonstration (projets [Démo] uniquement), comme la fiche projet attendue :
-- 2 mesures vérifiées (760 personnes, 15 %) et 2 mesures en attente de vérification.
insert into mesures_projet (projet_id, indicateur_id, date_mesure, valeur, statut, commentaire,
  saisi_par, verifie_par, date_verification, created_at, updated_at, is_deleted)
select i.projet_id, i.id, m.date_mesure, m.valeur, m.statut, m.commentaire,
  '9b2e8eaa-7252-4878-b1dd-b8f43529fb18',
  case when m.statut = 'VERIFIEE' then '9b2e8eaa-7252-4878-b1dd-b8f43529fb18' end,
  case when m.statut = 'VERIFIEE' then m.date_mesure + 30 end,
  now(), now(), false
from (values
  ('PRJ-DEMO-IND-02', date '2026-09-30', 760, 'VERIFIEE', 'Relevé de présence des sensibilisations de septembre'),
  ('PRJ-DEMO-IND-03', date '2026-10-31', 15, 'VERIFIEE', 'Avancement des travaux à fin octobre'),
  ('PRJ-DEMO-IND-02', date '2026-11-30', 812, 'SAISIE', 'Données de novembre, en attente de vérification'),
  ('PRJ-DEMO-IND-03', date '2026-11-30', 18, 'SAISIE', 'Avancement de fin novembre, en attente de vérification')
) as m(code, date_mesure, valeur, statut, commentaire)
join indicateurs i on i.code = m.code;
