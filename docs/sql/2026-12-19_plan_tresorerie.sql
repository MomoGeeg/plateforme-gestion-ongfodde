-- Plan de trésorerie : compléments de schéma.
-- Les autres sources du plan existent déjà :
--   tranches de convention   -> decaissements (statut ATTENDU, date_prevue), bailleur via financements
--   appels de fonds validés  -> appels_fonds (statut VALIDE, date_decaissement_prevue), sans mouvement de sortie lié
--   sous-activités validées  -> activites (parent_id non nul, statut_validation VALIDEE_RAF, date_prevu_debut),
--                               montant = somme de sous_activite_lignes.montant
--   salaires                 -> contrats ACTIFS, salaire_base, payés le jour parametres_financiers.jour_paie
--   seuil                    -> parametres_financiers.seuil_alerte_tresorerie

BEGIN;

-- 1. comptes_tresorerie : seule colonne manquante par rapport au cahier des charges.
ALTER TABLE comptes_tresorerie ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP;

-- 2. Budget de fonctionnement mensuel : aucune source n'existe (lignes_budgetaires « Fonctionnement »
--    est un budget annuel par projet, sans répartition par mois). Une ligne par mois.
CREATE TABLE IF NOT EXISTS previsions_fonctionnement (
    mois        DATE PRIMARY KEY CHECK (EXTRACT(DAY FROM mois) = 1),
    montant     NUMERIC(18,2) NOT NULL CHECK (montant >= 0),
    updated_at  TIMESTAMP NOT NULL DEFAULT now(),
    updated_by  UUID
);

COMMIT;
