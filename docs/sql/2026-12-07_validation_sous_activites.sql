-- Statut de validation des sous-activités, séparé de l'état d'exécution (statut_activite).
-- Appliqué en production le 2026-12-07 (migration validation_sous_activites), après accord de l'utilisateur. Vérifié : 14 débloquées, 15 validées RP, 3 en attente pour la démo ; activités réelles en PLANIFIEE.
--
-- Circuit : PLANIFIEE (proposée, en attente du RP)
--   -> VALIDEE_RP (validée par le RP, en attente de la décision du RAF)
--   -> DEBLOQUEE_RAF (le RAF débloque les fonds)
--   ou RENVOYEE (renvoyée à l'auteur avec un motif, il la reprend)
--
-- Le compteur « à valider » de la fiche projet compte les PLANIFIEE.

alter table activites
  add column if not exists statut_validation varchar(20) not null default 'PLANIFIEE'
    check (statut_validation in ('PLANIFIEE', 'VALIDEE_RP', 'DEBLOQUEE_RAF', 'RENVOYEE')),
  add column if not exists motif_validation text,
  add column if not exists validee_par uuid references users(id),
  add column if not exists date_validation timestamp;

-- Les activités existantes gardent la valeur par défaut PLANIFIEE : à confirmer
-- avec l'utilisateur, car on ne sait pas si elles ont été validées dans l'ancien circuit.

-- Données de démonstration (projet 1 [Démo] uniquement) :
-- 14 réalisées : débloquées par le RAF ; 7 en cours : validées par le RP ;
-- 3 proposées : en attente de validation (compteur « 3 à valider ») ; 8 planifiées validées.
update activites
set statut_validation = case
  when substring(titre from '\d+$')::int <= 14 then 'DEBLOQUEE_RAF'
  when substring(titre from '\d+$')::int <= 21 then 'VALIDEE_RP'
  when substring(titre from '\d+$')::int <= 24 then 'PLANIFIEE'
  else 'VALIDEE_RP' end
where projet_id = 'd0000000-0000-4000-8000-000000000001'
  and titre like 'Sous-activité [Démo] n°%';
