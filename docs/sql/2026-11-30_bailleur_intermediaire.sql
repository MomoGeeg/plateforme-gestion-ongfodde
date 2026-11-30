-- Intermédiaire du bailleur (une autre ONG par laquelle le bailleur finance le projet).
-- Facultatif. Pas de données existantes à reprendre.
ALTER TABLE projets ADD COLUMN IF NOT EXISTS bailleur_intermediaire varchar(200);
