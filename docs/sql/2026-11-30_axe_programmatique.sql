-- Axe programmatique du PTA (facultatif côté API). Déjà appliquée en production.
ALTER TABLE projets ADD COLUMN IF NOT EXISTS axe_programmatique varchar(200);
