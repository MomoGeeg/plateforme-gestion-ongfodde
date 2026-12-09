-- Trésorerie de la RAF : mouvements, appels de fonds, paramètres (09/12/2026). Après 2026-12-15_tresorerie.sql.
-- appels_fonds            : pièce unique du circuit d'appel de fonds (module minimal, sans écran pour l'instant).
--                           L'avance se retrouve par l'appel de fonds (avance_id).
-- mouvements_tresorerie   : entrées et sorties de chaque compte, avec leur statut de rapprochement.
-- comptes_tresorerie      : + plafond (caisse), + ordre_affichage (fixe la couleur côté frontend).
-- releves_tresorerie      : + solde_comptable ; écart = solde - solde_comptable (calculé, affiché s'il est non nul).
-- parametres_financiers   : clé / valeur (aucune table de paramètres n'existait).
-- Règles lues par GET /api/tresorerie (TresorerieService) :
--   entrées prévues  = décaissements de convention (decaissements) au statut ATTENDU, par date prévue ;
--   sorties prévues  = appels de fonds VALIDE sans mouvement de sortie + salaires des contrats actifs
--                      (salaire_base) au jour de paie ;
--   solde projeté    = solde actuel + cumul (entrées - sorties).

BEGIN;

CREATE TABLE IF NOT EXISTS appels_fonds (
  id                 uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  numero             varchar(30)   NOT NULL UNIQUE,
  projet_id          uuid          NOT NULL REFERENCES projets(id),
  sous_activite_id   uuid          REFERENCES activites(id),
  avance_id          uuid          REFERENCES avances(id),
  libelle            varchar(255)  NOT NULL,
  montant            numeric(18,2) NOT NULL CHECK (montant > 0),
  date_decaissement_prevue date    NOT NULL,
  statut             varchar(20)   NOT NULL DEFAULT 'SOUMIS'
                     CHECK (statut IN ('BROUILLON', 'SOUMIS', 'VALIDE', 'REJETE', 'ANNULE')),
  created_at         timestamp     NOT NULL DEFAULT now(),
  updated_at         timestamp,
  created_by         uuid          REFERENCES users(id),
  is_deleted         boolean       NOT NULL DEFAULT false
);

CREATE TABLE IF NOT EXISTS mouvements_tresorerie (
  id                   uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  compte_id            uuid          NOT NULL REFERENCES comptes_tresorerie(id) ON DELETE CASCADE,
  date_mouvement       date          NOT NULL,
  libelle              varchar(255)  NOT NULL,
  projet_id            uuid          REFERENCES projets(id),
  entree               numeric(18,2),
  sortie               numeric(18,2),
  statut_rapprochement varchar(20)   NOT NULL DEFAULT 'NON_RAPPROCHE'
                       CHECK (statut_rapprochement IN ('RAPPROCHE', 'NON_RAPPROCHE', 'ECART', 'PIECE_MANQUANTE')),
  depense_id           uuid          REFERENCES depenses(id),
  appel_fonds_id       uuid          REFERENCES appels_fonds(id),
  tranche_id           uuid          REFERENCES decaissements(id),
  mouvement_lie_id     uuid          REFERENCES mouvements_tresorerie(id) ON DELETE SET NULL,
  created_at           timestamp     NOT NULL DEFAULT now(),
  updated_at           timestamp,
  created_by           uuid          REFERENCES users(id),
  is_deleted           boolean       NOT NULL DEFAULT false,
  CONSTRAINT mouvements_tresorerie_un_sens CHECK (
    (entree IS NOT NULL AND entree > 0 AND sortie IS NULL)
    OR (sortie IS NOT NULL AND sortie > 0 AND entree IS NULL))
);

CREATE INDEX IF NOT EXISTS mouvements_tresorerie_compte_date ON mouvements_tresorerie (compte_id, date_mouvement DESC);
CREATE INDEX IF NOT EXISTS mouvements_tresorerie_appel ON mouvements_tresorerie (appel_fonds_id) WHERE appel_fonds_id IS NOT NULL;

ALTER TABLE comptes_tresorerie ADD COLUMN IF NOT EXISTS plafond numeric(18,2) CHECK (plafond IS NULL OR plafond > 0);
ALTER TABLE comptes_tresorerie ADD COLUMN IF NOT EXISTS ordre_affichage integer NOT NULL DEFAULT 100;

ALTER TABLE releves_tresorerie ADD COLUMN IF NOT EXISTS solde_comptable numeric(18,2);

CREATE TABLE IF NOT EXISTS parametres_financiers (
  cle         varchar(60)  PRIMARY KEY,
  valeur      varchar(255) NOT NULL,
  libelle     varchar(255),
  updated_at  timestamp    NOT NULL DEFAULT now(),
  updated_by  uuid REFERENCES users(id)
);

INSERT INTO parametres_financiers (cle, valeur, libelle) VALUES
  ('seuil_alerte_tresorerie', '30000000', 'Seuil d''alerte de trésorerie (F CFA)'),
  ('jour_paie',               '28',       'Jour de paie des salaires')
ON CONFLICT (cle) DO NOTHING;

COMMIT;
