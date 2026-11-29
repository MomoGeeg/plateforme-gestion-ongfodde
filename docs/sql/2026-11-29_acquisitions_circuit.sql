-- Circuit des acquisitions (29/11/2026), selon les corrections de l'agent de FODDE :
--   demande (tout utilisateur) -> validation du RP et du RAF dans le même temps (APPROUVEE)
--   -> bon de commande du comptable (BON_COMMANDE) -> vérification du bon par le RAF et le
--   Directeur exécutif dans le même temps (CONFORME).
-- Les anciennes acquisitions VALIDEE (validées par le RAF ou le RP) deviennent APPROUVEE :
-- elles passent ensuite par le bon de commande. Les achats en attente du RP (ATTENTE_RP)
-- redeviennent des demandes en attente de la double validation.

ALTER TYPE statut_acquisition RENAME VALUE 'VALIDEE' TO 'APPROUVEE';
ALTER TYPE statut_acquisition ADD VALUE IF NOT EXISTS 'BON_COMMANDE';
ALTER TYPE statut_acquisition ADD VALUE IF NOT EXISTS 'CONFORME';

UPDATE acquisitions SET statut = 'EN_ATTENTE' WHERE statut = 'ATTENTE_RP';

ALTER TABLE acquisitions
  ADD COLUMN IF NOT EXISTS valide_rp     boolean       NOT NULL DEFAULT false,
  ADD COLUMN IF NOT EXISTS valide_raf    boolean       NOT NULL DEFAULT false,
  ADD COLUMN IF NOT EXISTS bon_numero    varchar(50),
  ADD COLUMN IF NOT EXISTS bon_fournisseur varchar(200),
  ADD COLUMN IF NOT EXISTS bon_montant   numeric(18,2),
  ADD COLUMN IF NOT EXISTS bon_date      date,
  ADD COLUMN IF NOT EXISTS conforme_raf  boolean       NOT NULL DEFAULT false,
  ADD COLUMN IF NOT EXISTS conforme_de   boolean       NOT NULL DEFAULT false;

-- Journal : libellés d'étapes renommés comme le statut.
UPDATE historique_demandes SET statut_avant = 'APPROUVEE' WHERE type_demande = 'ACQUISITION' AND statut_avant = 'VALIDEE';
UPDATE historique_demandes SET statut_apres = 'APPROUVEE' WHERE type_demande = 'ACQUISITION' AND statut_apres = 'VALIDEE';
UPDATE historique_demandes SET statut_avant = 'EN_ATTENTE' WHERE type_demande = 'ACQUISITION' AND statut_avant = 'ATTENTE_RP';
UPDATE historique_demandes SET statut_apres = 'EN_ATTENTE' WHERE type_demande = 'ACQUISITION' AND statut_apres = 'ATTENTE_RP';
