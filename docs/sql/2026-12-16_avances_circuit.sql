-- Avances reliées au circuit (08/12/2026).
-- 1. Origine : une avance vient d'une mission (missions.avance_id, déjà en place) ou d'une sous-activité
--    validée par la RAF, dont le comptable débloque les fonds (avances.sous_activite_id, une avance au plus
--    par sous-activité). L'appel de fonds s'ajoutera quand son module existera.
-- 2. Justification : chaque justificatif (montant, date, pièces jointes) passe par le circuit JUSTIFICATIF
--    du moteur (validation de la RAF) ; l'avance est soldée quand les justificatifs validés couvrent son montant.
-- Données de démonstration : 2026-12-16_avances_demo.sql ; nettoyage : nettoyage_demo.sql.
-- Retour arrière : 2026-12-16_avances_circuit_retour.sql.

BEGIN;

ALTER TABLE avances ADD COLUMN IF NOT EXISTS sous_activite_id uuid REFERENCES activites(id);
CREATE UNIQUE INDEX IF NOT EXISTS avances_une_par_sous_activite
  ON avances (sous_activite_id) WHERE sous_activite_id IS NOT NULL AND is_deleted = false;

CREATE TABLE IF NOT EXISTS justifications_avance (
  id                 uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  avance_id          uuid          NOT NULL REFERENCES avances(id) ON DELETE CASCADE,
  montant            numeric(15,2) NOT NULL CHECK (montant > 0),
  date_justification date          NOT NULL,
  commentaire        text,
  statut             varchar(20)   NOT NULL DEFAULT 'EN_ATTENTE'
                     CHECK (statut IN ('EN_ATTENTE', 'VALIDEE', 'RENVOYEE')),
  motif_renvoi       text,
  soumis_par         uuid REFERENCES users(id),
  valide_par         uuid REFERENCES users(id),
  date_validation    timestamp,
  created_at         timestamp     NOT NULL DEFAULT now(),
  updated_at         timestamp,
  is_deleted         boolean       NOT NULL DEFAULT false
);
CREATE INDEX IF NOT EXISTS justifications_avance_avance ON justifications_avance (avance_id);

CREATE TABLE IF NOT EXISTS pieces_justification (
  id               uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  justification_id uuid         NOT NULL REFERENCES justifications_avance(id) ON DELETE CASCADE,
  nom              varchar(255) NOT NULL,
  chemin           text         NOT NULL,
  type_fichier     varchar(20),
  taille           bigint,
  ajoute_par       uuid REFERENCES users(id),
  created_at       timestamp    NOT NULL DEFAULT now(),
  updated_at       timestamp,
  is_deleted       boolean      NOT NULL DEFAULT false
);
CREATE INDEX IF NOT EXISTS pieces_justification_justification ON pieces_justification (justification_id);

COMMIT;
