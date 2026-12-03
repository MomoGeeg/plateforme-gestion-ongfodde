-- Statut des programmes géré par le système : BROUILLON, EN_VALIDATION, EN_COURS, CLOTURE.
-- Validations requises : celle du RAF et celle du Directeur exécutif.
-- Additif et sans perte. À appliquer AVANT le déploiement du backend qui contient ce statut.

ALTER TABLE programmes DROP CONSTRAINT IF EXISTS programmes_statut_check;
UPDATE programmes SET statut = 'BROUILLON' WHERE statut NOT IN ('BROUILLON', 'EN_VALIDATION', 'EN_COURS', 'CLOTURE');
ALTER TABLE programmes ALTER COLUMN statut SET DEFAULT 'BROUILLON';
ALTER TABLE programmes ADD CONSTRAINT programmes_statut_check
  CHECK (statut IN ('BROUILLON', 'EN_VALIDATION', 'EN_COURS', 'CLOTURE'));

ALTER TABLE programmes ADD COLUMN IF NOT EXISTS valide_raf BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE programmes ADD COLUMN IF NOT EXISTS valide_se BOOLEAN NOT NULL DEFAULT FALSE;
