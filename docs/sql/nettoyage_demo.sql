-- Nettoyage des données de démonstration [Démo].
-- Chaque chantier qui ajoute des données [Démo] ajoute ici la suppression correspondante.
-- Ne couvre pour l'instant que les données ajoutées depuis le 07/12/2026 ; les données [Démo]
-- plus anciennes (programmes, projets, budget 2026, sous-activités) ne sont pas encore listées.

BEGIN;

-- Trésorerie (2026-12-15_tresorerie_demo.sql) : les relevés partent avec leur compte (ON DELETE CASCADE).
DELETE FROM comptes_tresorerie WHERE nom_court LIKE '[Démo]%';

COMMIT;
