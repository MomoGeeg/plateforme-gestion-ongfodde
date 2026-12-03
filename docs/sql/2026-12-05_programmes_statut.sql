-- Statut des programmes géré par le système : BROUILLON, EN_VALIDATION, EN_COURS, CLOTURE.
-- Additif et sans perte : la table est vide ou ses anciennes valeurs sont converties en brouillon.
-- À appliquer AVANT le déploiement du backend qui contient ce statut.

ALTER TABLE programmes DROP CONSTRAINT IF EXISTS programmes_statut_check;
UPDATE programmes SET statut = 'BROUILLON' WHERE statut NOT IN ('BROUILLON', 'EN_VALIDATION', 'EN_COURS', 'CLOTURE');
ALTER TABLE programmes ALTER COLUMN statut SET DEFAULT 'BROUILLON';
ALTER TABLE programmes ADD CONSTRAINT programmes_statut_check
  CHECK (statut IN ('BROUILLON', 'EN_VALIDATION', 'EN_COURS', 'CLOTURE'));
