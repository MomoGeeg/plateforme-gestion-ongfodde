-- Avances : données de démonstration [Démo] (08/12/2026). À exécuter après 2026-12-16_avances_circuit.sql.
-- Trois avances nées du déblocage des fonds de sous-activités [Démo] validées par la RAF :
--   SA-DEMO-01 : 450 000 F octroyés le 04/11/2026, rien de justifié (plus de 30 jours) ;
--   SA-DEMO-02 :  37 500 F octroyés le 25/11/2026, 20 000 F justifiés et validés ;
--   SA-DEMO-03 : 300 000 F octroyés le 20/11/2026, un justificatif de 250 000 F en attente de la RAF
--                (étape JUSTIFICATIF ouverte dans le moteur, sans pièce jointe : donnée de démonstration).
-- Bénéficiaire : le responsable de la sous-activité. Marquage : motif « [Démo] … ».
-- Rejouable : ne recrée pas une avance déjà rattachée à la sous-activité. Nettoyage : nettoyage_demo.sql.

BEGIN;

INSERT INTO avances (beneficiaire_id, projet_id, montant, motif, date_octroi, statut, montant_justifie,
                     date_justification, sous_activite_id, created_by)
SELECT a.responsable_id, a.projet_id, v.montant, '[Démo] Sous-activité ' || a.code || ' ' || replace(a.titre, '[Démo] ', ''),
       v.octroi, v.statut::statut_avance, v.justifie, v.date_justif, a.id,
       (SELECT u.id FROM users u JOIN user_roles ur ON ur.user_id = u.id JOIN roles r ON r.id = ur.role_id
         WHERE r.nom = 'ROLE_RAF' AND cast(u.statut as text) = 'ACTIF' ORDER BY u.created_at LIMIT 1)
FROM activites a
JOIN (VALUES
  ('SA-DEMO-01', 450000, date '2026-11-04', 'EN_COURS',                     0, NULL::date),
  ('SA-DEMO-02',  37500, date '2026-11-25', 'PARTIELLEMENT_JUSTIFIEE',  20000, date '2026-12-02'),
  ('SA-DEMO-03', 300000, date '2026-11-20', 'EN_COURS',                     0, NULL::date)
) AS v(code, montant, octroi, statut, justifie, date_justif) ON v.code = a.code
WHERE a.parent_id IS NOT NULL AND a.is_deleted = false AND a.responsable_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM avances x WHERE x.sous_activite_id = a.id AND x.is_deleted = false);

-- SA-DEMO-02 : justificatif validé de 20 000 F.
INSERT INTO justifications_avance (avance_id, montant, date_justification, commentaire, statut, soumis_par,
                                   valide_par, date_validation)
SELECT av.id, 20000, date '2026-12-02', '[Démo] Factures carburant', 'VALIDEE', av.beneficiaire_id,
       av.created_by, timestamp '2026-12-03 10:00'
FROM avances av JOIN activites a ON a.id = av.sous_activite_id
WHERE a.code = 'SA-DEMO-02'
  AND NOT EXISTS (SELECT 1 FROM justifications_avance j WHERE j.avance_id = av.id);

-- SA-DEMO-03 : justificatif de 250 000 F en attente de la RAF, et son étape dans le moteur.
INSERT INTO justifications_avance (avance_id, montant, date_justification, commentaire, statut, soumis_par, created_at)
SELECT av.id, 250000, date '2026-12-05', '[Démo] Location de salle et collations', 'EN_ATTENTE',
       av.beneficiaire_id, timestamp '2026-12-05 09:00'
FROM avances av JOIN activites a ON a.id = av.sous_activite_id
WHERE a.code = 'SA-DEMO-03'
  AND NOT EXISTS (SELECT 1 FROM justifications_avance j WHERE j.avance_id = av.id);

INSERT INTO etape_demande (type_demande, demande_id, demandeur_id, phase, ordre, role_valideur, libelle, statut)
SELECT 'JUSTIFICATIF', j.id, j.soumis_par, 'DEMANDE', c.ordre, c.role_valideur, c.libelle, 'EN_ATTENTE'
FROM justifications_avance j
JOIN avances av ON av.id = j.avance_id
JOIN activites a ON a.id = av.sous_activite_id
JOIN circuit_validation c ON c.type_demande = 'JUSTIFICATIF' AND c.actif AND NOT c.repli
WHERE a.code = 'SA-DEMO-03' AND j.statut = 'EN_ATTENTE'
  AND NOT EXISTS (SELECT 1 FROM etape_demande e WHERE e.type_demande = 'JUSTIFICATIF' AND e.demande_id = j.id);

COMMIT;
