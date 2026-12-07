-- Trésorerie de la RAF (07/12/2026).
-- comptes_tresorerie  : les comptes (banque ou caisse), désignés par un nom court.
--                       Jamais de numéro de compte : seulement le nom de la banque.
-- releves_tresorerie  : les soldes relevés, compte par compte, et leur rapprochement.
-- Règles lues par GET /api/tableau-de-bord/raf (TableauDeBordRafService) :
--   solde d'un compte        = son dernier relevé (date_releve la plus récente) ;
--   trésorerie disponible    = somme des derniers relevés des comptes actifs ;
--   dernier rapprochement    = date_rapprochement la plus récente parmi les relevés rapprochés.
-- Données de démonstration : 2026-12-15_tresorerie_demo.sql ; nettoyage : nettoyage_demo.sql.

BEGIN;

CREATE TABLE IF NOT EXISTS comptes_tresorerie (
  id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  nom_court   varchar(60)  NOT NULL,
  type        varchar(10)  NOT NULL CHECK (type IN ('BANQUE', 'CAISSE')),
  banque      varchar(100),
  bailleur_id uuid REFERENCES bailleurs(id),
  actif       boolean      NOT NULL DEFAULT true,
  created_at  timestamp    NOT NULL DEFAULT now(),
  CONSTRAINT comptes_tresorerie_caisse_sans_banque CHECK (type = 'BANQUE' OR banque IS NULL)
);

CREATE TABLE IF NOT EXISTS releves_tresorerie (
  id                 uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  compte_id          uuid          NOT NULL REFERENCES comptes_tresorerie(id) ON DELETE CASCADE,
  date_releve        date          NOT NULL,
  solde              numeric(18,2) NOT NULL,
  rapproche          boolean       NOT NULL DEFAULT false,
  rapproche_par      uuid REFERENCES users(id),
  date_rapprochement date,
  created_at         timestamp     NOT NULL DEFAULT now(),
  CONSTRAINT releves_tresorerie_un_par_jour UNIQUE (compte_id, date_releve),
  CONSTRAINT releves_tresorerie_rapprochement CHECK (rapproche OR (rapproche_par IS NULL AND date_rapprochement IS NULL)),
  CONSTRAINT releves_tresorerie_date_rapprochement CHECK (NOT rapproche OR date_rapprochement IS NOT NULL)
);

CREATE INDEX IF NOT EXISTS releves_tresorerie_compte_date ON releves_tresorerie (compte_id, date_releve DESC);

COMMIT;
