-- Création d'un projet et répartition du budget (29/11/2026), selon les corrections de l'agent de FODDE :
-- - le coordonnateur (chargé de projet) n'est plus exigé à la création : il est désigné ensuite,
--   et reste obligatoire avant la soumission du projet (contrôle du montage) ;
-- - le budget est réparti en rubriques Salaires, Activités, Achats, Carburant, dont la somme ne
--   dépasse pas 90 % du budget : 10 % restent pour les imprévus.

ALTER TABLE projets ALTER COLUMN chef_projet_id DROP NOT NULL;

ALTER TABLE projets
  ADD COLUMN IF NOT EXISTS budget_salaires  numeric(18,2),
  ADD COLUMN IF NOT EXISTS budget_activites numeric(18,2),
  ADD COLUMN IF NOT EXISTS budget_achats    numeric(18,2),
  ADD COLUMN IF NOT EXISTS budget_carburant numeric(18,2);
