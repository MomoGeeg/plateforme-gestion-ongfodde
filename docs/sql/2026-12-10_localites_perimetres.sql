-- Localités : les bénéficiaires se rattachent à un périmètre (lieu avec un type), et non plus
-- Appliqué en production le 2026-12-10 (migration localites_perimetres), après accord. Vérifié : 3 marchés, 760 participants, 590 femmes.
-- NON APPLIQUÉ : à valider avant exécution en production.
--
-- Types proposés (à confirmer) : VILLAGE, MARCHE, ECOLE, QUARTIER, PERIMETRE, AUTRE.
-- Un périmètre appartient à un seul projet (règle existante) : un marché utilisé par deux
-- projets sera créé deux fois.
--
-- Données démo : les trois marchés du projet 1 [Démo] deviennent des périmètres de type MARCHE,
-- et leurs sous-activités leur sont rattachées (activites.perimetre_id).
-- Les projets réels n'ont aucun périmètre : leur liste de localités restera vide
-- tant que les périmètres ne sont pas créés.

alter table perimetres
  add column if not exists type_lieu varchar(30) not null default 'VILLAGE'
    check (type_lieu in ('VILLAGE', 'MARCHE', 'ECOLE', 'QUARTIER', 'PERIMETRE', 'AUTRE'));

insert into perimetres (id, projet_id, nom, village, type_lieu, created_at, updated_at, is_deleted)
values
  (gen_random_uuid(), 'd0000000-0000-4000-8000-000000000001', 'Marché central de Kolda', 'Kolda', 'MARCHE', now(), now(), false),
  (gen_random_uuid(), 'd0000000-0000-4000-8000-000000000001', 'Marché de Dabo', 'Dabo', 'MARCHE', now(), now(), false),
  (gen_random_uuid(), 'd0000000-0000-4000-8000-000000000001', 'Marché de Saré Bidji', 'Saré Bidji', 'MARCHE', now(), now(), false);

update activites a
set perimetre_id = p.id
from perimetres p
where p.projet_id = 'd0000000-0000-4000-8000-000000000001'
  and a.projet_id = 'd0000000-0000-4000-8000-000000000001'
  and a.titre like 'Sous-activité [Démo]%'
  and a.lieu = p.nom;
