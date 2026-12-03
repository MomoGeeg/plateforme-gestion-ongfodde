-- Fiche programme selon la maquette RP_ProgrammeFiche.
-- Additif uniquement : aucune donnée existante n'est modifiée. Idempotent.
-- À appliquer AVANT le déploiement du backend de la fiche programme.

ALTER TABLE programmes ADD COLUMN IF NOT EXISTS description TEXT;
ALTER TABLE programmes ADD COLUMN IF NOT EXISTS objectif_general TEXT;
ALTER TABLE programmes ADD COLUMN IF NOT EXISTS coordinateur_id UUID REFERENCES users (id);

-- Domaines d'intervention (un ou plusieurs)
CREATE TABLE IF NOT EXISTS programme_domaines (
  programme_id UUID NOT NULL REFERENCES programmes (id) ON DELETE CASCADE,
  domaine VARCHAR(120) NOT NULL,
  PRIMARY KEY (programme_id, domaine)
);

-- Objectifs spécifiques, dans l'ordre (OS1, OS2, ...)
CREATE TABLE IF NOT EXISTS programme_objectifs (
  id UUID DEFAULT gen_random_uuid() PRIMARY KEY,
  programme_id UUID NOT NULL REFERENCES programmes (id) ON DELETE CASCADE,
  ordre INTEGER NOT NULL,
  libelle TEXT NOT NULL,
  UNIQUE (programme_id, ordre)
);

-- Zone d'intervention (antennes ou départements)
CREATE TABLE IF NOT EXISTS programme_zones (
  programme_id UUID NOT NULL REFERENCES programmes (id) ON DELETE CASCADE,
  zone VARCHAR(200) NOT NULL,
  PRIMARY KEY (programme_id, zone)
);

-- Financement : une ligne par bailleur, et une ligne « fonds propres » (bailleur vide)
CREATE TABLE IF NOT EXISTS programme_financements (
  id UUID DEFAULT gen_random_uuid() PRIMARY KEY,
  programme_id UUID NOT NULL REFERENCES programmes (id) ON DELETE CASCADE,
  bailleur_id UUID REFERENCES bailleurs (id),
  numero_convention VARCHAR(100),
  montant NUMERIC(18, 2) NOT NULL DEFAULT 0,
  format_rapport VARCHAR(200)
);
