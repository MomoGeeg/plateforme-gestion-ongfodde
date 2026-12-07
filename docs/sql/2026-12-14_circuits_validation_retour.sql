-- Retour arrière de 2026-12-14_circuits_validation.sql : les statuts des demandes ne sont pas
-- touchés par ce chantier, seules les deux tables du moteur sont retirées.
BEGIN;
DROP TABLE IF EXISTS etape_demande;
DROP TABLE IF EXISTS circuit_validation;
COMMIT;
