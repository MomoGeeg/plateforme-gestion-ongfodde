-- Retour arrière de 2026-12-16_avances_circuit.sql (exécuter d'abord le nettoyage des avances [Démo]).
-- Les justificatifs et leurs pièces sont supprimés ; les étapes JUSTIFICATIF du moteur aussi.
BEGIN;
DELETE FROM etape_demande WHERE type_demande = 'JUSTIFICATIF';
DROP TABLE IF EXISTS pieces_justification;
DROP TABLE IF EXISTS justifications_avance;
DROP INDEX IF EXISTS avances_une_par_sous_activite;
ALTER TABLE avances DROP COLUMN IF EXISTS sous_activite_id;
COMMIT;
