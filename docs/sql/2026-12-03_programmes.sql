-- Programmes (regroupent plusieurs projets) et rattachement des projets.
-- À appliquer AVANT le déploiement du backend qui contient ProgrammeController.
-- Additif uniquement : aucune donnée existante n'est modifiée. Idempotent.

CREATE TABLE IF NOT EXISTS programmes (
  id UUID DEFAULT gen_random_uuid() PRIMARY KEY,
  code VARCHAR(30) NOT NULL UNIQUE,
  titre VARCHAR(300) NOT NULL,
  domaine VARCHAR(120),
  statut VARCHAR(30) NOT NULL DEFAULT 'EN_PREPARATION',
  date_debut DATE,
  date_fin DATE,
  CONSTRAINT programmes_statut_check CHECK (statut IN ('EN_PREPARATION', 'EN_COURS', 'CLOTURE'))
);

ALTER TABLE projets ADD COLUMN IF NOT EXISTS programme_id UUID REFERENCES programmes (id);
CREATE INDEX IF NOT EXISTS idx_projets_programme ON projets (programme_id);
