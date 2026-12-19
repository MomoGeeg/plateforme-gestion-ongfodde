-- Espace Comptabilité · données de démonstration [Démo] (NON exécuté).
-- À exécuter après 2026-12-19_espace_comptable_schema.sql. Tous les identifiants créés commencent par
-- « dc000000- » ; leur suppression est dans nettoyage_demo.sql (bloc « Espace Comptabilité »).
-- Demandeurs et valideurs : comptes [Démo] inactifs (demo-compta-NN@demo.invalid, mot de passe aléatoire
-- inconnu), aucune donnée de démo n'est rattachée à un employé réel.
-- Modifie aussi des données [Démo] de la trésorerie RAF : relevés ChildFund du 31/10 et du 30/11, et les
-- 3 mouvements ChildFund [Démo] de novembre (masqués, remplacés par ceux de l'appel ChildFund N°005-FY27),
-- pour que le rapprochement de novembre montre l'écart de 45 000 F des maquettes.

-- Sauvegarde des tables modifiées
create schema if not exists sauvegarde_20261219;
create table sauvegarde_20261219.releves_tresorerie as select * from releves_tresorerie;
create table sauvegarde_20261219.mouvements_tresorerie as select * from mouvements_tresorerie;
create table sauvegarde_20261219.comptes_tresorerie as select * from comptes_tresorerie;
create table sauvegarde_20261219.financements as select * from financements;
create table sauvegarde_20261219.parametres_financiers as select * from parametres_financiers;

begin;
-- 1. Comptes [Démo] inactifs (demandeurs, préparateur, valideurs passés)
insert into users (id, nom, prenom, email, mot_de_passe_hash, statut, created_by) values
  ('dc000000-0000-4000-8000-000100000001', 'Comptable', '[Démo]', 'demo-compta-01@demo.invalid', extensions.crypt(gen_random_uuid()::text, extensions.gen_salt('bf', 10)), 'INACTIF', 'demo-compta'),
  ('dc000000-0000-4000-8000-000100000002', 'RAF', '[Démo]', 'demo-compta-02@demo.invalid', extensions.crypt(gen_random_uuid()::text, extensions.gen_salt('bf', 10)), 'INACTIF', 'demo-compta'),
  ('dc000000-0000-4000-8000-000100000003', 'RP', '[Démo]', 'demo-compta-03@demo.invalid', extensions.crypt(gen_random_uuid()::text, extensions.gen_salt('bf', 10)), 'INACTIF', 'demo-compta'),
  ('dc000000-0000-4000-8000-000100000004', 'Directrice exécutive', '[Démo]', 'demo-compta-04@demo.invalid', extensions.crypt(gen_random_uuid()::text, extensions.gen_salt('bf', 10)), 'INACTIF', 'demo-compta'),
  ('dc000000-0000-4000-8000-000100000005', 'Superviseur 1', '[Démo]', 'demo-compta-05@demo.invalid', extensions.crypt(gen_random_uuid()::text, extensions.gen_salt('bf', 10)), 'INACTIF', 'demo-compta'),
  ('dc000000-0000-4000-8000-000100000006', 'Animatrice 12', '[Démo]', 'demo-compta-06@demo.invalid', extensions.crypt(gen_random_uuid()::text, extensions.gen_salt('bf', 10)), 'INACTIF', 'demo-compta'),
  ('dc000000-0000-4000-8000-000100000007', 'RP 1', '[Démo]', 'demo-compta-07@demo.invalid', extensions.crypt(gen_random_uuid()::text, extensions.gen_salt('bf', 10)), 'INACTIF', 'demo-compta'),
  ('dc000000-0000-4000-8000-000100000008', 'RP 2', '[Démo]', 'demo-compta-08@demo.invalid', extensions.crypt(gen_random_uuid()::text, extensions.gen_salt('bf', 10)), 'INACTIF', 'demo-compta'),
  ('dc000000-0000-4000-8000-000100000009', 'Technicien horticole 4', '[Démo]', 'demo-compta-09@demo.invalid', extensions.crypt(gen_random_uuid()::text, extensions.gen_salt('bf', 10)), 'INACTIF', 'demo-compta'),
  ('dc000000-0000-4000-8000-00010000000a', 'Animateur 3', '[Démo]', 'demo-compta-10@demo.invalid', extensions.crypt(gen_random_uuid()::text, extensions.gen_salt('bf', 10)), 'INACTIF', 'demo-compta'),
  ('dc000000-0000-4000-8000-00010000000b', 'Animatrice 1', '[Démo]', 'demo-compta-11@demo.invalid', extensions.crypt(gen_random_uuid()::text, extensions.gen_salt('bf', 10)), 'INACTIF', 'demo-compta');
insert into user_roles (user_id, role_id) select x.u::uuid, r.id from (values
  ('dc000000-0000-4000-8000-000100000001', 'ROLE_COMPTABLE'),
  ('dc000000-0000-4000-8000-000100000002', 'ROLE_RAF'),
  ('dc000000-0000-4000-8000-000100000003', 'ROLE_RESPONSABLE_PROGRAMMES'),
  ('dc000000-0000-4000-8000-000100000004', 'ROLE_SE'),
  ('dc000000-0000-4000-8000-000100000005', 'ROLE_SUPERVISEUR'),
  ('dc000000-0000-4000-8000-000100000006', 'ROLE_ANIMATEUR'),
  ('dc000000-0000-4000-8000-000100000007', 'ROLE_CHARGE_PROGRAMME'),
  ('dc000000-0000-4000-8000-000100000008', 'ROLE_CHARGE_PROGRAMME'),
  ('dc000000-0000-4000-8000-000100000009', 'ROLE_TECHNICIEN_TERRAIN'),
  ('dc000000-0000-4000-8000-00010000000a', 'ROLE_ANIMATEUR'),
  ('dc000000-0000-4000-8000-00010000000b', 'ROLE_ANIMATEUR')
) as x(u, role) join roles r on r.nom = x.role;

-- 2. Paramétrage des comptes, conventions et projets [Démo]
update comptes_tresorerie set prefixe_numero = 'Principal', format_exercice = 'ANNEE', mois_debut_exercice = 1, code_journal_sage = 'BQ1' where id = 'bd9af56a-dc5b-4ad2-a6f0-ec9b4f89f7e2';
update comptes_tresorerie set prefixe_numero = 'AECID', format_exercice = 'ANNEE', mois_debut_exercice = 1, code_journal_sage = 'BQ2' where id = 'b04d2560-8ba9-453f-847b-4a97c4a07e02';
update comptes_tresorerie set prefixe_numero = 'ChildFund', format_exercice = 'FY', mois_debut_exercice = 7, code_journal_sage = 'BQ3' where id = 'f195bc73-2f7c-4965-91c1-99c0dd4d74d0';
update comptes_tresorerie set prefixe_numero = 'Caisse', format_exercice = 'ANNEE', mois_debut_exercice = 1, code_journal_sage = 'CA1' where id = '3c10da1c-0343-49bf-8fb1-437cc0ddaa11';
update financements set libelle_court = 'ChildFund FY27', code_analytique = 'CF FY27' where id = 'd0000000-0000-4000-8000-000000000228';
update financements set libelle_court = 'AECID', code_analytique = 'AECID' where id = 'b3140281-804e-411e-a2b6-481c0a6ffdfb';
update financements set libelle_court = 'AEXCID', code_analytique = 'AEXCID' where id = 'd0000000-0000-4000-8000-000000000225';
update financements set libelle_court = 'USAID', code_analytique = 'USAID' where id = 'd0000000-0000-4000-8000-000000000226';
update financements set libelle_court = 'AEXCID', code_analytique = 'AEXCID' where id = 'd0000000-0000-4000-8000-0000000000f1';
update projets set code_analytique = 'AC' where id = 'd0000000-0000-4000-8000-000000000224';
update projets set code_analytique = 'ID' where id = 'd0000000-0000-4000-8000-000000000001';
update projets set code_analytique = 'DA' where id = 'd0000000-0000-4000-8000-000000000221';
update projets set code_analytique = 'FtF' where id = 'd0000000-0000-4000-8000-000000000222';
update projets set code_analytique = 'LF' where id = 'd0000000-0000-4000-8000-000000000002';
update parametres_financiers set valeur = '4581', updated_at = now() where cle = 'sage_compte_tranches';

-- 3. Lignes budgétaires des conventions [Démo] (compte Sage manquant sur 3.5 : cas « À renseigner »)
insert into lignes_budget_projet (id, projet_id, financement_id, code, intitule, rubrique, categorie, montant, compte_sage, ordre) values
  ('dc000000-0000-4000-8000-000300000001', 'd0000000-0000-4000-8000-000000000224', 'd0000000-0000-4000-8000-000000000228', '4.13', 'Carburant', 'Parrainage', 'DEPLACEMENTS', 320000, '6061', 101),
  ('dc000000-0000-4000-8000-000300000002', 'd0000000-0000-4000-8000-000000000224', 'd0000000-0000-4000-8000-000000000228', '4.07', 'Réunions', 'Parrainage', 'ACTIVITES', 1296126, '6132', 102),
  ('dc000000-0000-4000-8000-000300000003', 'd0000000-0000-4000-8000-000000000224', 'd0000000-0000-4000-8000-000000000228', '4.3', 'Matériel', 'Parrainage', 'EQUIPEMENT', 1200000, '6064', 103),
  ('dc000000-0000-4000-8000-000300000004', 'd0000000-0000-4000-8000-000000000224', 'd0000000-0000-4000-8000-000000000228', '4.02', 'Per diem', 'Parrainage', 'ACTIVITES', 2400000, '6256', 104),
  ('dc000000-0000-4000-8000-000300000005', 'd0000000-0000-4000-8000-000000000224', 'd0000000-0000-4000-8000-000000000228', '5.13', 'Communication', 'Program Support', 'FONCTIONNEMENT', 1393874, '6281', 105),
  ('dc000000-0000-4000-8000-000300000006', 'd0000000-0000-4000-8000-000000000224', 'd0000000-0000-4000-8000-000000000228', '3.5', 'Éducation', 'Parrainage', 'ACTIVITES', 3000000, null, 106),
  ('dc000000-0000-4000-8000-000300000007', 'd0000000-0000-4000-8000-000000000001', 'b3140281-804e-411e-a2b6-481c0a6ffdfb', '2.3', 'Sensibilisation', null, 'ACTIVITES', 3000000, '6238', 107),
  ('dc000000-0000-4000-8000-000300000008', 'd0000000-0000-4000-8000-000000000001', 'b3140281-804e-411e-a2b6-481c0a6ffdfb', '2.2', 'Collecte', null, 'ACTIVITES', 4000000, '6248', 108),
  ('dc000000-0000-4000-8000-000300000009', 'd0000000-0000-4000-8000-000000000001', 'b3140281-804e-411e-a2b6-481c0a6ffdfb', '3.2', 'Équipements', null, 'EQUIPEMENT', 6000000, '2441', 109),
  ('dc000000-0000-4000-8000-00030000000a', 'd0000000-0000-4000-8000-000000000221', 'd0000000-0000-4000-8000-000000000225', '2.1', 'Formations', null, 'ACTIVITES', 2500000, '6283', 110),
  ('dc000000-0000-4000-8000-00030000000b', 'd0000000-0000-4000-8000-000000000221', 'd0000000-0000-4000-8000-000000000225', '3.1', 'Intrants', null, 'ACTIVITES', 1500000, '6022', 111),
  ('dc000000-0000-4000-8000-00030000000c', 'd0000000-0000-4000-8000-000000000221', 'd0000000-0000-4000-8000-000000000225', '3.3', 'Petit matériel', null, 'EQUIPEMENT', 1000000, '6064', 112),
  ('dc000000-0000-4000-8000-00030000000d', 'd0000000-0000-4000-8000-000000000222', 'd0000000-0000-4000-8000-000000000226', '1.4', 'Missions', null, 'DEPLACEMENTS', 2000000, '6061', 113),
  ('dc000000-0000-4000-8000-00030000000e', 'd0000000-0000-4000-8000-000000000002', 'd0000000-0000-4000-8000-0000000000f1', '2.4', 'Ateliers', null, 'ACTIVITES', 1500000, '6132', 114);

-- 4. Activités parentes [Démo] (une par projet)
insert into activites (id, projet_id, titre, date_prevu_debut, date_prevu_fin, statut, statut_validation, code) values
  ('dc000000-0000-4000-8000-000200000001', 'd0000000-0000-4000-8000-000000000224', '[Démo] Activités de l''espace Comptabilité', date '2026-07-01', date '2027-06-30', 'EN_COURS', 'VALIDEE_RAF', 'ACT-DEMO-C1'),
  ('dc000000-0000-4000-8000-000200000002', 'd0000000-0000-4000-8000-000000000001', '[Démo] Activités de l''espace Comptabilité', date '2026-07-01', date '2027-06-30', 'EN_COURS', 'VALIDEE_RAF', 'ACT-DEMO-C2'),
  ('dc000000-0000-4000-8000-000200000003', 'd0000000-0000-4000-8000-000000000221', '[Démo] Activités de l''espace Comptabilité', date '2026-07-01', date '2027-06-30', 'EN_COURS', 'VALIDEE_RAF', 'ACT-DEMO-C3'),
  ('dc000000-0000-4000-8000-000200000004', 'd0000000-0000-4000-8000-000000000222', '[Démo] Activités de l''espace Comptabilité', date '2026-07-01', date '2027-06-30', 'EN_COURS', 'VALIDEE_RAF', 'ACT-DEMO-C4'),
  ('dc000000-0000-4000-8000-000200000005', 'd0000000-0000-4000-8000-000000000002', '[Démo] Activités de l''espace Comptabilité', date '2026-07-01', date '2027-06-30', 'EN_COURS', 'VALIDEE_RAF', 'ACT-DEMO-C5');

-- 5. Demandes d'origine validées [Démo] : sous-activités, une mission, une demande d'achat
insert into activites (id, projet_id, parent_id, titre, date_prevu_debut, date_prevu_fin, statut, type_activite, statut_validation, code, responsable_id, created_by, soumise_le, valide_rp_par, date_valide_rp, validee_par, date_validation, ligne_budget_id) values
  ('dc000000-0000-4000-8000-000400000001', 'd0000000-0000-4000-8000-000000000224', 'dc000000-0000-4000-8000-000200000001', '[Démo] Per diem formation des relais', date '2026-11-02', date '2026-11-02' + 5, 'REALISEE', 'SOUS_ACTIVITE', 'VALIDEE_RAF', 'SA-0081', 'dc000000-0000-4000-8000-000100000008', 'dc000000-0000-4000-8000-000100000008', date '2026-11-02' - 2, 'dc000000-0000-4000-8000-000100000003', date '2026-11-02' - 1, 'dc000000-0000-4000-8000-000100000002', date '2026-11-02', 'dc000000-0000-4000-8000-000300000004'),
  ('dc000000-0000-4000-8000-000400000002', 'd0000000-0000-4000-8000-000000000224', 'dc000000-0000-4000-8000-000200000001', '[Démo] DFC octobre · [Opérateur télécom]', date '2026-11-02', date '2026-11-02' + 5, 'REALISEE', 'SOUS_ACTIVITE', 'VALIDEE_RAF', 'SA-0082', 'dc000000-0000-4000-8000-000100000001', 'dc000000-0000-4000-8000-000100000001', date '2026-11-02' - 2, 'dc000000-0000-4000-8000-000100000003', date '2026-11-02' - 1, 'dc000000-0000-4000-8000-000100000002', date '2026-11-02', 'dc000000-0000-4000-8000-000300000005'),
  ('dc000000-0000-4000-8000-000400000003', 'd0000000-0000-4000-8000-000000000224', 'dc000000-0000-4000-8000-000200000001', '[Démo] Provision carburant superviseurs', date '2026-11-02', date '2026-11-02' + 5, 'REALISEE', 'SOUS_ACTIVITE', 'VALIDEE_RAF', 'SA-0083', 'dc000000-0000-4000-8000-000100000005', 'dc000000-0000-4000-8000-000100000005', date '2026-11-02' - 2, 'dc000000-0000-4000-8000-000100000003', date '2026-11-02' - 1, 'dc000000-0000-4000-8000-000100000002', date '2026-11-02', 'dc000000-0000-4000-8000-000300000001'),
  ('dc000000-0000-4000-8000-000400000004', 'd0000000-0000-4000-8000-000000000224', 'dc000000-0000-4000-8000-000200000001', '[Démo] Réunions des comités', date '2026-11-02', date '2026-11-02' + 5, 'REALISEE', 'SOUS_ACTIVITE', 'VALIDEE_RAF', 'SA-0084', 'dc000000-0000-4000-8000-000100000006', 'dc000000-0000-4000-8000-000100000006', date '2026-11-02' - 2, 'dc000000-0000-4000-8000-000100000003', date '2026-11-02' - 1, 'dc000000-0000-4000-8000-000100000002', date '2026-11-02', 'dc000000-0000-4000-8000-000300000002'),
  ('dc000000-0000-4000-8000-000400000005', 'd0000000-0000-4000-8000-000000000224', 'dc000000-0000-4000-8000-000200000001', '[Démo] Per diem sensibilisation', date '2026-11-02', date '2026-11-02' + 5, 'REALISEE', 'SOUS_ACTIVITE', 'VALIDEE_RAF', 'SA-0085', 'dc000000-0000-4000-8000-00010000000b', 'dc000000-0000-4000-8000-00010000000b', date '2026-11-02' - 2, 'dc000000-0000-4000-8000-000100000003', date '2026-11-02' - 1, 'dc000000-0000-4000-8000-000100000002', date '2026-11-02', 'dc000000-0000-4000-8000-000300000004'),
  ('dc000000-0000-4000-8000-000400000006', 'd0000000-0000-4000-8000-000000000224', 'dc000000-0000-4000-8000-000200000001', '[Démo] Location salle atelier', date '2026-11-02', date '2026-11-02' + 5, 'REALISEE', 'SOUS_ACTIVITE', 'VALIDEE_RAF', 'SA-0086', 'dc000000-0000-4000-8000-000100000008', 'dc000000-0000-4000-8000-000100000008', date '2026-11-02' - 2, 'dc000000-0000-4000-8000-000100000003', date '2026-11-02' - 1, 'dc000000-0000-4000-8000-000100000002', date '2026-11-02', 'dc000000-0000-4000-8000-000300000002'),
  ('dc000000-0000-4000-8000-000400000007', 'd0000000-0000-4000-8000-000000000001', 'dc000000-0000-4000-8000-000200000002', '[Démo] Sensibilisation des vendeuses', date '2026-11-18', date '2026-11-18' + 5, 'REALISEE', 'SOUS_ACTIVITE', 'VALIDEE_RAF', 'SA-0087', 'dc000000-0000-4000-8000-00010000000b', 'dc000000-0000-4000-8000-00010000000b', date '2026-11-18' - 2, 'dc000000-0000-4000-8000-000100000003', date '2026-11-18' - 1, 'dc000000-0000-4000-8000-000100000002', date '2026-11-18', 'dc000000-0000-4000-8000-000300000007'),
  ('dc000000-0000-4000-8000-000400000008', 'd0000000-0000-4000-8000-000000000001', 'dc000000-0000-4000-8000-000200000002', '[Démo] Collecte marché Boucotte', date '2026-11-18', date '2026-11-18' + 5, 'REALISEE', 'SOUS_ACTIVITE', 'VALIDEE_RAF', 'SA-0088', 'dc000000-0000-4000-8000-00010000000a', 'dc000000-0000-4000-8000-00010000000a', date '2026-11-18' - 2, 'dc000000-0000-4000-8000-000100000003', date '2026-11-18' - 1, 'dc000000-0000-4000-8000-000100000002', date '2026-11-18', 'dc000000-0000-4000-8000-000300000008'),
  ('dc000000-0000-4000-8000-000400000009', 'd0000000-0000-4000-8000-000000000001', 'dc000000-0000-4000-8000-000200000002', '[Démo] Atelier avec les bouchers', date '2026-11-18', date '2026-11-18' + 5, 'REALISEE', 'SOUS_ACTIVITE', 'VALIDEE_RAF', 'SA-0089', 'dc000000-0000-4000-8000-00010000000b', 'dc000000-0000-4000-8000-00010000000b', date '2026-11-18' - 2, 'dc000000-0000-4000-8000-000100000003', date '2026-11-18' - 1, 'dc000000-0000-4000-8000-000100000002', date '2026-11-18', 'dc000000-0000-4000-8000-000300000007'),
  ('dc000000-0000-4000-8000-00040000000a', 'd0000000-0000-4000-8000-000000000001', 'dc000000-0000-4000-8000-000200000002', '[Démo] Visite des points de collecte', date '2026-11-18', date '2026-11-18' + 5, 'REALISEE', 'SOUS_ACTIVITE', 'VALIDEE_RAF', 'SA-0090', 'dc000000-0000-4000-8000-00010000000a', 'dc000000-0000-4000-8000-00010000000a', date '2026-11-18' - 2, 'dc000000-0000-4000-8000-000100000003', date '2026-11-18' - 1, 'dc000000-0000-4000-8000-000100000002', date '2026-11-18', 'dc000000-0000-4000-8000-000300000008'),
  ('dc000000-0000-4000-8000-00040000000b', 'd0000000-0000-4000-8000-000000000001', 'dc000000-0000-4000-8000-000200000002', '[Démo] Achat de brouettes', date '2026-11-18', date '2026-11-18' + 5, 'REALISEE', 'SOUS_ACTIVITE', 'VALIDEE_RAF', 'SA-0091', 'dc000000-0000-4000-8000-00010000000a', 'dc000000-0000-4000-8000-00010000000a', date '2026-11-18' - 2, 'dc000000-0000-4000-8000-000100000003', date '2026-11-18' - 1, 'dc000000-0000-4000-8000-000100000002', date '2026-11-18', 'dc000000-0000-4000-8000-000300000009'),
  ('dc000000-0000-4000-8000-00040000000c', 'd0000000-0000-4000-8000-000000000001', 'dc000000-0000-4000-8000-000200000002', '[Démo] Collecte marché Saint-Maur', date '2026-11-18', date '2026-11-18' + 5, 'REALISEE', 'SOUS_ACTIVITE', 'VALIDEE_RAF', 'SA-0092', 'dc000000-0000-4000-8000-00010000000a', 'dc000000-0000-4000-8000-00010000000a', date '2026-11-18' - 2, 'dc000000-0000-4000-8000-000100000003', date '2026-11-18' - 1, 'dc000000-0000-4000-8000-000100000002', date '2026-11-18', 'dc000000-0000-4000-8000-000300000008'),
  ('dc000000-0000-4000-8000-00040000000d', 'd0000000-0000-4000-8000-000000000222', 'dc000000-0000-4000-8000-000200000004', '[Démo] Carburant mission Kolda', date '2026-11-16', date '2026-11-16' + 5, 'REALISEE', 'SOUS_ACTIVITE', 'VALIDEE_RAF', 'SA-0093', 'dc000000-0000-4000-8000-000100000007', 'dc000000-0000-4000-8000-000100000007', date '2026-11-16' - 2, 'dc000000-0000-4000-8000-000100000003', date '2026-11-16' - 1, 'dc000000-0000-4000-8000-000100000002', date '2026-11-16', 'dc000000-0000-4000-8000-00030000000d'),
  ('dc000000-0000-4000-8000-00040000000e', 'd0000000-0000-4000-8000-000000000224', 'dc000000-0000-4000-8000-000200000001', '[Démo] Per diem formation des relais · décembre', (current_date - 10), (current_date - 10) + 5, 'PLANIFIEE', 'SOUS_ACTIVITE', 'VALIDEE_RAF', 'SA-0094', 'dc000000-0000-4000-8000-000100000008', 'dc000000-0000-4000-8000-000100000008', (current_date - 10) - 2, 'dc000000-0000-4000-8000-000100000003', (current_date - 10) - 1, 'dc000000-0000-4000-8000-000100000002', (current_date - 10), 'dc000000-0000-4000-8000-000300000004'),
  ('dc000000-0000-4000-8000-00040000000f', 'd0000000-0000-4000-8000-000000000224', 'dc000000-0000-4000-8000-000200000001', '[Démo] Per diem sensibilisation · décembre', (current_date - 10), (current_date - 10) + 5, 'PLANIFIEE', 'SOUS_ACTIVITE', 'VALIDEE_RAF', 'SA-0095', 'dc000000-0000-4000-8000-00010000000b', 'dc000000-0000-4000-8000-00010000000b', (current_date - 10) - 2, 'dc000000-0000-4000-8000-000100000003', (current_date - 10) - 1, 'dc000000-0000-4000-8000-000100000002', (current_date - 10), 'dc000000-0000-4000-8000-000300000004'),
  ('dc000000-0000-4000-8000-000400000010', 'd0000000-0000-4000-8000-000000000224', 'dc000000-0000-4000-8000-000200000001', '[Démo] Location salle atelier parrainage', (current_date - 10), (current_date - 10) + 5, 'PLANIFIEE', 'SOUS_ACTIVITE', 'VALIDEE_RAF', 'SA-0096', 'dc000000-0000-4000-8000-000100000008', 'dc000000-0000-4000-8000-000100000008', (current_date - 10) - 2, 'dc000000-0000-4000-8000-000100000003', (current_date - 10) - 1, 'dc000000-0000-4000-8000-000100000002', (current_date - 10), 'dc000000-0000-4000-8000-000300000002'),
  ('dc000000-0000-4000-8000-000400000011', 'd0000000-0000-4000-8000-000000000002', 'dc000000-0000-4000-8000-000200000005', '[Démo] Location salle atelier OP', (current_date - 8), (current_date - 8) + 5, 'PLANIFIEE', 'SOUS_ACTIVITE', 'VALIDEE_RAF', 'SA-0097', 'dc000000-0000-4000-8000-000100000008', 'dc000000-0000-4000-8000-000100000008', (current_date - 8) - 2, 'dc000000-0000-4000-8000-000100000003', (current_date - 8) - 1, 'dc000000-0000-4000-8000-000100000002', (current_date - 8), 'dc000000-0000-4000-8000-00030000000e'),
  ('dc000000-0000-4000-8000-000400000012', 'd0000000-0000-4000-8000-000000000002', 'dc000000-0000-4000-8000-000200000005', '[Démo] Per diem atelier OP', (current_date - 8), (current_date - 8) + 5, 'PLANIFIEE', 'SOUS_ACTIVITE', 'VALIDEE_RAF', 'SA-0098', 'dc000000-0000-4000-8000-000100000008', 'dc000000-0000-4000-8000-000100000008', (current_date - 8) - 2, 'dc000000-0000-4000-8000-000100000003', (current_date - 8) - 1, 'dc000000-0000-4000-8000-000100000002', (current_date - 8), 'dc000000-0000-4000-8000-00030000000e'),
  ('dc000000-0000-4000-8000-000400000013', 'd0000000-0000-4000-8000-000000000001', 'dc000000-0000-4000-8000-000200000002', '[Démo] Sensibilisation des commerçantes', (current_date - 4), (current_date - 4) + 5, 'PLANIFIEE', 'SOUS_ACTIVITE', 'VALIDEE_RAF', 'SA-0099', 'dc000000-0000-4000-8000-00010000000b', 'dc000000-0000-4000-8000-00010000000b', (current_date - 4) - 2, 'dc000000-0000-4000-8000-000100000003', (current_date - 4) - 1, 'dc000000-0000-4000-8000-000100000002', (current_date - 4), 'dc000000-0000-4000-8000-000300000007'),
  ('dc000000-0000-4000-8000-000400000014', 'd0000000-0000-4000-8000-000000000001', 'dc000000-0000-4000-8000-000200000002', '[Démo] Achat de petit matériel de collecte', (current_date - 4), (current_date - 4) + 5, 'PLANIFIEE', 'SOUS_ACTIVITE', 'VALIDEE_RAF', 'SA-0100', 'dc000000-0000-4000-8000-00010000000a', 'dc000000-0000-4000-8000-00010000000a', (current_date - 4) - 2, 'dc000000-0000-4000-8000-000100000003', (current_date - 4) - 1, 'dc000000-0000-4000-8000-000100000002', (current_date - 4), 'dc000000-0000-4000-8000-000300000009'),
  ('dc000000-0000-4000-8000-000400000015', 'd0000000-0000-4000-8000-000000000001', 'dc000000-0000-4000-8000-000200000002', '[Démo] Caravane de sensibilisation', (current_date - 4), (current_date - 4) + 5, 'PLANIFIEE', 'SOUS_ACTIVITE', 'VALIDEE_RAF', 'SA-0101', 'dc000000-0000-4000-8000-00010000000b', 'dc000000-0000-4000-8000-00010000000b', (current_date - 4) - 2, 'dc000000-0000-4000-8000-000100000003', (current_date - 4) - 1, 'dc000000-0000-4000-8000-000100000002', (current_date - 4), 'dc000000-0000-4000-8000-000300000007'),
  ('dc000000-0000-4000-8000-000400000016', 'd0000000-0000-4000-8000-000000000224', 'dc000000-0000-4000-8000-000200000001', '[Démo] Dotation carburant superviseurs', (current_date - 3), (current_date - 3) + 5, 'PLANIFIEE', 'SOUS_ACTIVITE', 'VALIDEE_RAF', 'SA-0106', 'dc000000-0000-4000-8000-000100000005', 'dc000000-0000-4000-8000-000100000005', (current_date - 3) - 2, 'dc000000-0000-4000-8000-000100000003', (current_date - 3) - 1, 'dc000000-0000-4000-8000-000100000002', (current_date - 3), 'dc000000-0000-4000-8000-000300000001'),
  ('dc000000-0000-4000-8000-000400000017', 'd0000000-0000-4000-8000-000000000224', 'dc000000-0000-4000-8000-000200000001', '[Démo] Réunion des comités villageois', (current_date - 2), (current_date - 2) + 5, 'PLANIFIEE', 'SOUS_ACTIVITE', 'VALIDEE_RAF', 'SA-0109', 'dc000000-0000-4000-8000-000100000006', 'dc000000-0000-4000-8000-000100000006', (current_date - 2) - 2, 'dc000000-0000-4000-8000-000100000003', (current_date - 2) - 1, 'dc000000-0000-4000-8000-000100000002', (current_date - 2), 'dc000000-0000-4000-8000-000300000002'),
  ('dc000000-0000-4000-8000-000400000018', 'd0000000-0000-4000-8000-000000000221', 'dc000000-0000-4000-8000-000200000003', '[Démo] Formation au compost · 25 femmes', (current_date - 5), (current_date - 5) + 5, 'PLANIFIEE', 'SOUS_ACTIVITE', 'VALIDEE_RAF', 'SA-0102', 'dc000000-0000-4000-8000-000100000009', 'dc000000-0000-4000-8000-000100000009', (current_date - 5) - 2, 'dc000000-0000-4000-8000-000100000003', (current_date - 5) - 1, 'dc000000-0000-4000-8000-000100000002', (current_date - 5), 'dc000000-0000-4000-8000-00030000000a'),
  ('dc000000-0000-4000-8000-000400000019', 'd0000000-0000-4000-8000-000000000224', 'dc000000-0000-4000-8000-000200000001', '[Démo] Per diem animateurs · décembre', (current_date - 1), (current_date - 1) + 5, 'PLANIFIEE', 'SOUS_ACTIVITE', 'VALIDEE_RAF', 'SA-0110', 'dc000000-0000-4000-8000-000100000006', 'dc000000-0000-4000-8000-000100000006', (current_date - 1) - 2, 'dc000000-0000-4000-8000-000100000003', (current_date - 1) - 1, 'dc000000-0000-4000-8000-000100000002', (current_date - 1), 'dc000000-0000-4000-8000-000300000004'),
  ('dc000000-0000-4000-8000-00040000001a', 'd0000000-0000-4000-8000-000000000224', 'dc000000-0000-4000-8000-000200000001', '[Démo] Collation réunion des parents parrainés', (current_date - 6), (current_date - 6) + 5, 'PLANIFIEE', 'SOUS_ACTIVITE', 'VALIDEE_RAF', 'SA-0112', 'dc000000-0000-4000-8000-000100000006', 'dc000000-0000-4000-8000-000100000006', (current_date - 6) - 2, 'dc000000-0000-4000-8000-000100000003', (current_date - 6) - 1, 'dc000000-0000-4000-8000-000100000002', (current_date - 6), 'dc000000-0000-4000-8000-000300000002');
insert into sous_activite_lignes (activite_id, rubrique, quantite, unite, prix_unitaire, montant)
select a.id, substr(a.titre, 8), 1, 'forfait', x.m, x.m from (values
  ('dc000000-0000-4000-8000-000400000001'::uuid, 640000),
  ('dc000000-0000-4000-8000-000400000002'::uuid, 493874),
  ('dc000000-0000-4000-8000-000400000003'::uuid, 150000),
  ('dc000000-0000-4000-8000-000400000004'::uuid, 90000),
  ('dc000000-0000-4000-8000-000400000005'::uuid, 420000),
  ('dc000000-0000-4000-8000-000400000006'::uuid, 446126),
  ('dc000000-0000-4000-8000-000400000007'::uuid, 300000),
  ('dc000000-0000-4000-8000-000400000008'::uuid, 380000),
  ('dc000000-0000-4000-8000-000400000009'::uuid, 250000),
  ('dc000000-0000-4000-8000-00040000000a'::uuid, 180000),
  ('dc000000-0000-4000-8000-00040000000b'::uuid, 600000),
  ('dc000000-0000-4000-8000-00040000000c'::uuid, 410000),
  ('dc000000-0000-4000-8000-00040000000d'::uuid, 45000),
  ('dc000000-0000-4000-8000-00040000000e'::uuid, 640000),
  ('dc000000-0000-4000-8000-00040000000f'::uuid, 420000),
  ('dc000000-0000-4000-8000-000400000010'::uuid, 460000),
  ('dc000000-0000-4000-8000-000400000011'::uuid, 260000),
  ('dc000000-0000-4000-8000-000400000012'::uuid, 160000),
  ('dc000000-0000-4000-8000-000400000013'::uuid, 420000),
  ('dc000000-0000-4000-8000-000400000014'::uuid, 300000),
  ('dc000000-0000-4000-8000-000400000015'::uuid, 340000),
  ('dc000000-0000-4000-8000-000400000016'::uuid, 50000),
  ('dc000000-0000-4000-8000-000400000017'::uuid, 45000),
  ('dc000000-0000-4000-8000-000400000018'::uuid, 610000),
  ('dc000000-0000-4000-8000-000400000019'::uuid, 120000),
  ('dc000000-0000-4000-8000-00040000001a'::uuid, 60000)
) as x(i, m) join activites a on a.id = x.i;
insert into missions (id, employe_id, projet_id, destination, date_debut, date_fin, motif, budget_estime, statut, reference, ligne_budget_id, created_by)
values ('dc000000-0000-4000-8000-000600000001', 'dc000000-0000-4000-8000-000100000007', 'd0000000-0000-4000-8000-000000000222', 'Sédhiou', (current_date + 3), (current_date + 5), '[Démo] Mission de suivi Sédhiou', 75000, 'VALIDEE', 'OM-2026-044', 'dc000000-0000-4000-8000-00030000000d', 'dc000000-0000-4000-8000-000100000007');
insert into acquisitions (id, designation, justification, categorie, projet_id, valeur, date_acquisition, soumis_par_id, statut, valide_rp, valide_raf, reference, ligne_budget_id)
values ('dc000000-0000-4000-8000-000700000001', '[Démo] Bacs de tri · 40 unités', 'Pro forma retenue', 'EQUIPEMENT', 'd0000000-0000-4000-8000-000000000001', 1850000, (current_date - 1), 'dc000000-0000-4000-8000-00010000000a', 'APPROUVEE', true, true, 'ACH-0031', 'dc000000-0000-4000-8000-000300000009');

-- 6. Fournisseurs [Démo]
insert into fournisseurs (id, nom, adresse) values
  ('dc000000-0000-4000-8000-000800000001', '[Librairie A]', 'Marché Pata · Kolda'),
  ('dc000000-0000-4000-8000-000800000002', '[Librairie B]', 'Kolda centre'),
  ('dc000000-0000-4000-8000-000800000003', '[Papeterie C]', 'Ziguinchor'),
  ('dc000000-0000-4000-8000-000800000004', '[Fournisseur D]', 'Kolda'),
  ('dc000000-0000-4000-8000-000800000005', '[Loueur E]', 'Kolda'),
  ('dc000000-0000-4000-8000-000800000006', '[Fournisseur F]', 'Ziguinchor'),
  ('dc000000-0000-4000-8000-000800000007', '[Quincaillerie G]', 'Kolda'),
  ('dc000000-0000-4000-8000-000800000008', '[Opérateur télécom]', 'Dakar'),
  ('dc000000-0000-4000-8000-000800000009', '[Semencier H]', 'Kolda'),
  ('dc000000-0000-4000-8000-00080000000a', '[Semencier I]', 'Vélingara'),
  ('dc000000-0000-4000-8000-00080000000b', '[Semencier J]', 'Tambacounda'),
  ('dc000000-0000-4000-8000-00080000000c', '[Imprimerie K]', 'Ziguinchor'),
  ('dc000000-0000-4000-8000-00080000000d', '[Bazar L]', 'Kolda');

-- 7. Demandes de pro forma [Démo], articles et offres (une ligne par fournisseur consulté)
insert into demandes_proforma (id, numero, objet, demandeur_id, projet_id, ligne_budget_id, date_limite, statut, motif_choix, created_by) values
  ('dc000000-0000-4000-8000-000900000001', 'PF-2026-016', '[Démo] Poubelles de tri · 20 unités', 'dc000000-0000-4000-8000-00010000000a', 'd0000000-0000-4000-8000-000000000001', 'dc000000-0000-4000-8000-000300000009', (current_date + 5), 'A_ENVOYER', null, 'dc000000-0000-4000-8000-00010000000a'),
  ('dc000000-0000-4000-8000-000900000002', 'PF-2026-015', '[Démo] Semences maraîchères', 'dc000000-0000-4000-8000-000100000009', 'd0000000-0000-4000-8000-000000000221', 'dc000000-0000-4000-8000-00030000000b', (current_date - 0), 'EN_COURS', null, 'dc000000-0000-4000-8000-000100000009'),
  ('dc000000-0000-4000-8000-000900000003', 'PF-2026-014', '[Démo] Fournitures de bureau parrainage', 'dc000000-0000-4000-8000-000100000001', 'd0000000-0000-4000-8000-000000000224', 'dc000000-0000-4000-8000-000300000003', date '2026-12-10', 'A_COMPARER', null, 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000900000004', 'PF-2026-013', '[Démo] Kits scolaires · 120 enfants', 'dc000000-0000-4000-8000-000100000008', 'd0000000-0000-4000-8000-000000000224', 'dc000000-0000-4000-8000-000300000006', date '2026-12-04', 'A_COMPARER', null, 'dc000000-0000-4000-8000-000100000008'),
  ('dc000000-0000-4000-8000-000900000005', 'PF-2026-012', '[Démo] Location véhicule mission Kolda', 'dc000000-0000-4000-8000-000100000007', 'd0000000-0000-4000-8000-000000000222', 'dc000000-0000-4000-8000-00030000000d', date '2026-11-28', 'BC_EMIS', null, 'dc000000-0000-4000-8000-000100000007'),
  ('dc000000-0000-4000-8000-000900000006', 'PF-2026-011', '[Démo] Gilets de visibilité', 'dc000000-0000-4000-8000-00010000000b', 'd0000000-0000-4000-8000-000000000001', 'dc000000-0000-4000-8000-000300000009', date '2026-11-20', 'BC_EMIS', null, 'dc000000-0000-4000-8000-00010000000b'),
  ('dc000000-0000-4000-8000-000900000007', 'PF-2026-010', '[Démo] Fournitures de bureau parrainage · 1re commande', 'dc000000-0000-4000-8000-000100000001', 'd0000000-0000-4000-8000-000000000224', 'dc000000-0000-4000-8000-000300000003', date '2026-12-05', 'BC_EMIS', null, 'dc000000-0000-4000-8000-000100000001');
insert into proforma_articles (proforma_id, ordre, designation, unite, quantite) values
  ('dc000000-0000-4000-8000-000900000001', 1, 'Poubelle de tri 120 L', 'Unité', 20),
  ('dc000000-0000-4000-8000-000900000002', 1, 'Semences d''oignon', 'Kg', 10),
  ('dc000000-0000-4000-8000-000900000002', 2, 'Semences de tomate', 'Kg', 5),
  ('dc000000-0000-4000-8000-000900000003', 1, 'Cartouche 30A', 'Cartouche', 8),
  ('dc000000-0000-4000-8000-000900000003', 2, 'Cartouche 106A', 'Cartouche', 8),
  ('dc000000-0000-4000-8000-000900000003', 3, 'Carton papier rame', 'Carton', 9),
  ('dc000000-0000-4000-8000-000900000003', 4, 'Paquet de stylos', 'Paquet', 5),
  ('dc000000-0000-4000-8000-000900000003', 5, 'Paquet d''enveloppes A4', 'Paquet', 8),
  ('dc000000-0000-4000-8000-000900000003', 6, 'Paquet de trombones', 'Paquet', 15),
  ('dc000000-0000-4000-8000-000900000003', 7, 'Paquet de ciseaux', 'Paquet', 4),
  ('dc000000-0000-4000-8000-000900000003', 8, 'Bouteille d''encre Epson 103', 'Bouteille', 8),
  ('dc000000-0000-4000-8000-000900000004', 1, 'Kit scolaire complet', 'Kit', 120),
  ('dc000000-0000-4000-8000-000900000005', 1, 'Location véhicule 4x4 avec chauffeur', 'Jour', 4),
  ('dc000000-0000-4000-8000-000900000006', 1, 'Gilet de visibilité', 'Unité', 60),
  ('dc000000-0000-4000-8000-000900000007', 1, 'Cartouche 30A', 'Cartouche', 8),
  ('dc000000-0000-4000-8000-000900000007', 2, 'Cartouche 106A', 'Cartouche', 8),
  ('dc000000-0000-4000-8000-000900000007', 3, 'Carton papier rame', 'Carton', 9),
  ('dc000000-0000-4000-8000-000900000007', 4, 'Paquet de stylos', 'Paquet', 5),
  ('dc000000-0000-4000-8000-000900000007', 5, 'Paquet d''enveloppes A4', 'Paquet', 8),
  ('dc000000-0000-4000-8000-000900000007', 6, 'Paquet de trombones', 'Paquet', 15),
  ('dc000000-0000-4000-8000-000900000007', 7, 'Paquet de ciseaux', 'Paquet', 4),
  ('dc000000-0000-4000-8000-000900000007', 8, 'Bouteille d''encre Epson 103', 'Bouteille', 8),
  ('dc000000-0000-4000-8000-000900000007', 9, 'Paquet de crayons couleurs', 'Paquet', 4),
  ('dc000000-0000-4000-8000-000900000007', 10, 'Paquet d''agrafes', 'Paquet', 10),
  ('dc000000-0000-4000-8000-000900000007', 11, 'Agrafeuse petit modèle', 'Unité', 1),
  ('dc000000-0000-4000-8000-000900000007', 12, 'Paquet de crayons noirs', 'Paquet', 1);
insert into proforma_offres (id, proforma_id, fournisseur_id, date_reception, montant_ttc, delai_jours, retenue) values
  ('dc000000-0000-4000-8000-000a00000001', 'dc000000-0000-4000-8000-000900000001', 'dc000000-0000-4000-8000-000800000004', null, null, null, false),
  ('dc000000-0000-4000-8000-000a00000002', 'dc000000-0000-4000-8000-000900000001', 'dc000000-0000-4000-8000-000800000007', null, null, null, false),
  ('dc000000-0000-4000-8000-000a00000003', 'dc000000-0000-4000-8000-000900000001', 'dc000000-0000-4000-8000-00080000000d', null, null, null, false),
  ('dc000000-0000-4000-8000-000a00000004', 'dc000000-0000-4000-8000-000900000002', 'dc000000-0000-4000-8000-000800000009', (current_date - 3), 395000, 2, false),
  ('dc000000-0000-4000-8000-000a00000005', 'dc000000-0000-4000-8000-000900000002', 'dc000000-0000-4000-8000-00080000000a', (current_date - 2), 412000, 4, false),
  ('dc000000-0000-4000-8000-000a00000006', 'dc000000-0000-4000-8000-000900000002', 'dc000000-0000-4000-8000-00080000000b', null, null, null, false),
  ('dc000000-0000-4000-8000-000a00000007', 'dc000000-0000-4000-8000-000900000003', 'dc000000-0000-4000-8000-000800000001', date '2026-12-08', 687000, 1, false),
  ('dc000000-0000-4000-8000-000a00000008', 'dc000000-0000-4000-8000-000900000003', 'dc000000-0000-4000-8000-000800000002', date '2026-12-09', 742500, 3, false),
  ('dc000000-0000-4000-8000-000a00000009', 'dc000000-0000-4000-8000-000900000003', 'dc000000-0000-4000-8000-000800000003', date '2026-12-10', 715000, 5, false),
  ('dc000000-0000-4000-8000-000a0000000a', 'dc000000-0000-4000-8000-000900000004', 'dc000000-0000-4000-8000-000800000002', date '2026-12-02', 1980000, 4, false),
  ('dc000000-0000-4000-8000-000a0000000b', 'dc000000-0000-4000-8000-000900000004', 'dc000000-0000-4000-8000-00080000000c', date '2026-12-03', 1860000, 6, false),
  ('dc000000-0000-4000-8000-000a0000000c', 'dc000000-0000-4000-8000-000900000004', 'dc000000-0000-4000-8000-00080000000d', date '2026-12-04', 2050000, 3, false),
  ('dc000000-0000-4000-8000-000a0000000d', 'dc000000-0000-4000-8000-000900000005', 'dc000000-0000-4000-8000-000800000005', date '2026-11-26', 540000, 1, true),
  ('dc000000-0000-4000-8000-000a0000000e', 'dc000000-0000-4000-8000-000900000005', 'dc000000-0000-4000-8000-000800000004', date '2026-11-27', 600000, 2, false),
  ('dc000000-0000-4000-8000-000a0000000f', 'dc000000-0000-4000-8000-000900000005', 'dc000000-0000-4000-8000-00080000000d', date '2026-11-28', 585000, 1, false),
  ('dc000000-0000-4000-8000-000a00000010', 'dc000000-0000-4000-8000-000900000006', 'dc000000-0000-4000-8000-000800000006', date '2026-11-18', 312000, 7, true),
  ('dc000000-0000-4000-8000-000a00000011', 'dc000000-0000-4000-8000-000900000006', 'dc000000-0000-4000-8000-00080000000c', date '2026-11-19', 340000, 10, false),
  ('dc000000-0000-4000-8000-000a00000012', 'dc000000-0000-4000-8000-000900000007', 'dc000000-0000-4000-8000-000800000001', date '2026-12-04', 687000, 1, true),
  ('dc000000-0000-4000-8000-000a00000013', 'dc000000-0000-4000-8000-000900000007', 'dc000000-0000-4000-8000-000800000002', date '2026-12-05', 742500, 3, false),
  ('dc000000-0000-4000-8000-000a00000014', 'dc000000-0000-4000-8000-000900000007', 'dc000000-0000-4000-8000-000800000003', date '2026-12-05', 715000, 5, false);

-- 8. Bons de commande [Démo] (circuit ACHAT · BON_COMMANDE validé par la RAF puis la Directrice exécutive)
insert into bons_commande (id, numero, reference_bailleur, fournisseur_id, proforma_id, offre_id, projet_id, ligne_budget_id, compte_id, total_ttc, date_emission, signe_par, date_livraison_prevue, lieu_livraison, modalites_paiement, statut, date_livraison, facture_numero, facture_date, created_by) values
  ('dc000000-0000-4000-8000-000b00000001', 'BC-2026-023', 'FODDE – AECID N°006/2026', 'dc000000-0000-4000-8000-000800000004', null, null, 'd0000000-0000-4000-8000-000000000001', 'dc000000-0000-4000-8000-000300000009', 'b04d2560-8ba9-453f-847b-4a97c4a07e02', 1850000, (current_date - 6), 'dc000000-0000-4000-8000-000100000004', (current_date + 4), 'Marché central de Kolda', 'Par virement après réception', 'EMIS', null, null, null, 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000b00000002', 'BC-2026-022', 'FODDE – USAID N°003/2026', 'dc000000-0000-4000-8000-000800000005', 'dc000000-0000-4000-8000-000900000005', 'dc000000-0000-4000-8000-000a0000000d', 'd0000000-0000-4000-8000-000000000222', 'dc000000-0000-4000-8000-00030000000d', 'bd9af56a-dc5b-4ad2-a6f0-ec9b4f89f7e2', 540000, date '2026-11-30', 'dc000000-0000-4000-8000-000100000004', date '2026-12-05', 'Siège FODDE, Kolda', 'Par chèque après la mission', 'EMIS', null, null, null, 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000b00000003', 'BC-2026-021', 'FODDE – ChildFund N°002/FY27', 'dc000000-0000-4000-8000-000800000001', 'dc000000-0000-4000-8000-000900000007', 'dc000000-0000-4000-8000-000a00000012', 'd0000000-0000-4000-8000-000000000224', 'dc000000-0000-4000-8000-000300000003', 'f195bc73-2f7c-4965-91c1-99c0dd4d74d0', 687000, date '2026-12-08', 'dc000000-0000-4000-8000-000100000004', date '2026-12-10', 'dans nos locaux', 'Par chèque après réception et acceptation', 'FACTURE', date '2026-12-10', 'F-2026-118', (current_date - 7), 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000b00000004', 'BC-2026-020', 'FODDE – AECID N°005/2026', 'dc000000-0000-4000-8000-000800000006', 'dc000000-0000-4000-8000-000900000006', 'dc000000-0000-4000-8000-000a00000010', 'd0000000-0000-4000-8000-000000000001', 'dc000000-0000-4000-8000-000300000009', 'b04d2560-8ba9-453f-847b-4a97c4a07e02', 312000, date '2026-11-24', 'dc000000-0000-4000-8000-000100000004', date '2026-12-02', 'Siège FODDE, Kolda', 'Par chèque après réception', 'FACTURE', date '2026-12-02', 'FF-0457', (current_date - 2), 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000b00000005', 'BC-2026-019', 'FODDE – AEXCID N°004/2026', 'dc000000-0000-4000-8000-000800000007', null, null, 'd0000000-0000-4000-8000-000000000221', 'dc000000-0000-4000-8000-00030000000c', 'bd9af56a-dc5b-4ad2-a6f0-ec9b4f89f7e2', 455000, date '2026-11-12', 'dc000000-0000-4000-8000-000100000004', date '2026-11-25', 'Siège FODDE, Kolda', 'Par chèque après réception', 'PAYE', date '2026-11-20', 'QG-2211', date '2026-11-21', 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000b00000006', 'BC-2026-018', 'FODDE – AEXCID N°003/2026', 'dc000000-0000-4000-8000-000800000002', null, null, 'd0000000-0000-4000-8000-000000000002', 'dc000000-0000-4000-8000-00030000000e', 'bd9af56a-dc5b-4ad2-a6f0-ec9b4f89f7e2', 128000, date '2026-11-10', 'dc000000-0000-4000-8000-000100000004', date '2026-11-20', 'Siège FODDE, Kolda', 'Par chèque après réception', 'PAYE', date '2026-11-19', 'LB-0931', date '2026-11-20', 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000b00000007', 'BC-2026-016', 'FODDE – ChildFund N°001/FY27', 'dc000000-0000-4000-8000-000800000008', null, null, 'd0000000-0000-4000-8000-000000000224', 'dc000000-0000-4000-8000-000300000005', 'f195bc73-2f7c-4965-91c1-99c0dd4d74d0', 498000, date '2026-11-03', 'dc000000-0000-4000-8000-000100000004', date '2026-11-30', 'Siège FODDE, Kolda', 'Par virement à réception de facture', 'FACTURE', date '2026-11-30', '1187', (current_date - 5), 'dc000000-0000-4000-8000-000100000001');
insert into bon_commande_articles (bon_commande_id, ordre, designation, unite, quantite, prix_unitaire) values
  ('dc000000-0000-4000-8000-000b00000001', 1, 'Broyeur de déchets organiques', 'Unité', 1, 1850000),
  ('dc000000-0000-4000-8000-000b00000002', 1, 'Location véhicule 4x4 avec chauffeur', 'Jour', 4, 135000),
  ('dc000000-0000-4000-8000-000b00000003', 1, 'Cartouche 30A', 'Cartouche', 8, 25000),
  ('dc000000-0000-4000-8000-000b00000003', 2, 'Cartouche 106A', 'Cartouche', 8, 30000),
  ('dc000000-0000-4000-8000-000b00000003', 3, 'Carton papier rame', 'Carton', 9, 17000),
  ('dc000000-0000-4000-8000-000b00000003', 4, 'Paquet de stylos', 'Paquet', 5, 4000),
  ('dc000000-0000-4000-8000-000b00000003', 5, 'Paquet d''enveloppes A4', 'Paquet', 8, 3000),
  ('dc000000-0000-4000-8000-000b00000003', 6, 'Paquet de trombones', 'Paquet', 15, 500),
  ('dc000000-0000-4000-8000-000b00000003', 7, 'Paquet de ciseaux', 'Paquet', 4, 3000),
  ('dc000000-0000-4000-8000-000b00000003', 8, 'Bouteille d''encre Epson 103', 'Bouteille', 8, 2000),
  ('dc000000-0000-4000-8000-000b00000003', 9, 'Paquet de crayons couleurs', 'Paquet', 4, 1000),
  ('dc000000-0000-4000-8000-000b00000003', 10, 'Paquet d''agrafes', 'Paquet', 10, 500),
  ('dc000000-0000-4000-8000-000b00000003', 11, 'Agrafeuse petit modèle', 'Unité', 1, 5000),
  ('dc000000-0000-4000-8000-000b00000003', 12, 'Paquet de crayons noirs', 'Paquet', 1, 500),
  ('dc000000-0000-4000-8000-000b00000004', 1, 'Gilet de visibilité', 'Unité', 60, 5200),
  ('dc000000-0000-4000-8000-000b00000005', 1, 'Lot de petit matériel agricole', 'Lot', 1, 455000),
  ('dc000000-0000-4000-8000-000b00000006', 1, 'Fournitures pour atelier', 'Lot', 1, 128000),
  ('dc000000-0000-4000-8000-000b00000007', 1, 'DFC novembre · forfait téléphonie et internet', 'Mois', 1, 498000);

-- 9. Appels de fonds [Démo] dans tous les statuts
insert into appels_fonds (id, numero, compte_id, exercice, numero_ordre, date_appel, statut, montant, prepare_par, created_by, soumis_le, valide_le) values
  ('dc000000-0000-4000-8000-000c00000001', 'ChildFund N°005-FY27', 'f195bc73-2f7c-4965-91c1-99c0dd4d74d0', 'FY27', 5, date '2026-11-03', 'DECAISSE', 2240000, 'dc000000-0000-4000-8000-000100000001', 'dc000000-0000-4000-8000-000100000001', date '2026-11-03' + 1, date '2026-11-05'),
  ('dc000000-0000-4000-8000-000c00000002', 'Principal N°030-2026', 'bd9af56a-dc5b-4ad2-a6f0-ec9b4f89f7e2', '2026', 30, date '2026-11-18', 'DECAISSE', 628000, 'dc000000-0000-4000-8000-000100000001', 'dc000000-0000-4000-8000-000100000001', date '2026-11-18' + 1, date '2026-11-20'),
  ('dc000000-0000-4000-8000-000c00000003', 'AECID N°011-2026', 'b04d2560-8ba9-453f-847b-4a97c4a07e02', '2026', 11, date '2026-11-20', 'DECAISSE', 2120000, 'dc000000-0000-4000-8000-000100000001', 'dc000000-0000-4000-8000-000100000001', date '2026-11-20' + 1, date '2026-11-22'),
  ('dc000000-0000-4000-8000-000c00000004', 'ChildFund N°006-FY27', 'f195bc73-2f7c-4965-91c1-99c0dd4d74d0', 'FY27', 6, (current_date - 9), 'VALIDE', 1520000, 'dc000000-0000-4000-8000-000100000001', 'dc000000-0000-4000-8000-000100000001', (current_date - 9) + 1, (current_date - 5)),
  ('dc000000-0000-4000-8000-000c00000005', 'Principal N°031-2026', 'bd9af56a-dc5b-4ad2-a6f0-ec9b4f89f7e2', '2026', 31, (current_date - 7), 'VALIDATION_RP', 420000, 'dc000000-0000-4000-8000-000100000001', 'dc000000-0000-4000-8000-000100000001', (current_date - 7) + 1, null),
  ('dc000000-0000-4000-8000-000c00000006', 'AECID N°012-2026', 'b04d2560-8ba9-453f-847b-4a97c4a07e02', '2026', 12, (current_date - 3), 'VALIDATION_RAF', 1060000, 'dc000000-0000-4000-8000-000100000001', 'dc000000-0000-4000-8000-000100000001', (current_date - 3) + 1, null),
  ('dc000000-0000-4000-8000-000c00000007', 'ChildFund N°007-FY27', 'f195bc73-2f7c-4965-91c1-99c0dd4d74d0', 'FY27', 7, (current_date - 1), 'BROUILLON', 1280000, 'dc000000-0000-4000-8000-000100000001', 'dc000000-0000-4000-8000-000100000001', null, null);
insert into lignes_appel_fonds (id, appel_fonds_id, ordre, origine, origine_id, objet, beneficiaire, ligne_budget_id, montant, mode_decaissement) values
  ('dc000000-0000-4000-8000-000d00000001', 'dc000000-0000-4000-8000-000c00000001', 1, 'SOUS_ACTIVITE', 'dc000000-0000-4000-8000-000400000001', 'Per diem formation des relais', '[RP 2]', 'dc000000-0000-4000-8000-000300000004', 640000, 'ESPECES'),
  ('dc000000-0000-4000-8000-000d00000002', 'dc000000-0000-4000-8000-000c00000001', 2, 'SOUS_ACTIVITE', 'dc000000-0000-4000-8000-000400000002', 'DFC octobre · [Opérateur télécom]', '[Opérateur télécom]', 'dc000000-0000-4000-8000-000300000005', 493874, 'VIREMENT'),
  ('dc000000-0000-4000-8000-000d00000003', 'dc000000-0000-4000-8000-000c00000001', 3, 'SOUS_ACTIVITE', 'dc000000-0000-4000-8000-000400000003', 'Provision carburant superviseurs', '[Superviseur 1]', 'dc000000-0000-4000-8000-000300000001', 150000, 'ESPECES'),
  ('dc000000-0000-4000-8000-000d00000004', 'dc000000-0000-4000-8000-000c00000001', 4, 'SOUS_ACTIVITE', 'dc000000-0000-4000-8000-000400000004', 'Réunions des comités', '[Animatrice 12]', 'dc000000-0000-4000-8000-000300000002', 90000, 'ESPECES'),
  ('dc000000-0000-4000-8000-000d00000005', 'dc000000-0000-4000-8000-000c00000001', 5, 'SOUS_ACTIVITE', 'dc000000-0000-4000-8000-000400000005', 'Per diem sensibilisation', '[Animatrice 1]', 'dc000000-0000-4000-8000-000300000004', 420000, 'ESPECES'),
  ('dc000000-0000-4000-8000-000d00000006', 'dc000000-0000-4000-8000-000c00000001', 6, 'SOUS_ACTIVITE', 'dc000000-0000-4000-8000-000400000006', 'Location salle atelier', '[Hôtel B]', 'dc000000-0000-4000-8000-000300000002', 446126, 'CHEQUE'),
  ('dc000000-0000-4000-8000-000d00000007', 'dc000000-0000-4000-8000-000c00000002', 1, 'SOUS_ACTIVITE', 'dc000000-0000-4000-8000-00040000000d', 'Carburant mission Kolda', '[RP 1]', 'dc000000-0000-4000-8000-00030000000d', 45000, 'ESPECES'),
  ('dc000000-0000-4000-8000-000d00000008', 'dc000000-0000-4000-8000-000c00000002', 2, 'FACTURE', 'dc000000-0000-4000-8000-000b00000005', 'Règlement [Quincaillerie G] · petit matériel agricole', '[Quincaillerie G]', 'dc000000-0000-4000-8000-00030000000c', 455000, 'CHEQUE'),
  ('dc000000-0000-4000-8000-000d00000009', 'dc000000-0000-4000-8000-000c00000002', 3, 'FACTURE', 'dc000000-0000-4000-8000-000b00000006', 'Règlement [Librairie B] · fournitures atelier', '[Librairie B]', 'dc000000-0000-4000-8000-00030000000e', 128000, 'CHEQUE'),
  ('dc000000-0000-4000-8000-000d0000000a', 'dc000000-0000-4000-8000-000c00000003', 1, 'SOUS_ACTIVITE', 'dc000000-0000-4000-8000-000400000007', 'Sensibilisation des vendeuses', '[Animatrice 1]', 'dc000000-0000-4000-8000-000300000007', 300000, 'ESPECES'),
  ('dc000000-0000-4000-8000-000d0000000b', 'dc000000-0000-4000-8000-000c00000003', 2, 'SOUS_ACTIVITE', 'dc000000-0000-4000-8000-000400000008', 'Collecte marché Boucotte', '[Animateur 3]', 'dc000000-0000-4000-8000-000300000008', 380000, 'ESPECES'),
  ('dc000000-0000-4000-8000-000d0000000c', 'dc000000-0000-4000-8000-000c00000003', 3, 'SOUS_ACTIVITE', 'dc000000-0000-4000-8000-000400000009', 'Atelier avec les bouchers', '[Animatrice 1]', 'dc000000-0000-4000-8000-000300000007', 250000, 'ESPECES'),
  ('dc000000-0000-4000-8000-000d0000000d', 'dc000000-0000-4000-8000-000c00000003', 4, 'SOUS_ACTIVITE', 'dc000000-0000-4000-8000-00040000000a', 'Visite des points de collecte', '[Animateur 3]', 'dc000000-0000-4000-8000-000300000008', 180000, 'ESPECES'),
  ('dc000000-0000-4000-8000-000d0000000e', 'dc000000-0000-4000-8000-000c00000003', 5, 'SOUS_ACTIVITE', 'dc000000-0000-4000-8000-00040000000b', 'Achat de brouettes', '[Animateur 3]', 'dc000000-0000-4000-8000-000300000009', 600000, 'CHEQUE'),
  ('dc000000-0000-4000-8000-000d0000000f', 'dc000000-0000-4000-8000-000c00000003', 6, 'SOUS_ACTIVITE', 'dc000000-0000-4000-8000-00040000000c', 'Collecte marché Saint-Maur', '[Animateur 3]', 'dc000000-0000-4000-8000-000300000008', 410000, 'ESPECES'),
  ('dc000000-0000-4000-8000-000d00000010', 'dc000000-0000-4000-8000-000c00000004', 1, 'SOUS_ACTIVITE', 'dc000000-0000-4000-8000-00040000000e', 'Per diem formation des relais · décembre', '[RP 2]', 'dc000000-0000-4000-8000-000300000004', 640000, 'ESPECES'),
  ('dc000000-0000-4000-8000-000d00000011', 'dc000000-0000-4000-8000-000c00000004', 2, 'SOUS_ACTIVITE', 'dc000000-0000-4000-8000-00040000000f', 'Per diem sensibilisation · décembre', '[Animatrice 1]', 'dc000000-0000-4000-8000-000300000004', 420000, 'ESPECES'),
  ('dc000000-0000-4000-8000-000d00000012', 'dc000000-0000-4000-8000-000c00000004', 3, 'SOUS_ACTIVITE', 'dc000000-0000-4000-8000-000400000010', 'Location salle atelier parrainage', '[Hôtel B]', 'dc000000-0000-4000-8000-000300000002', 460000, 'CHEQUE'),
  ('dc000000-0000-4000-8000-000d00000013', 'dc000000-0000-4000-8000-000c00000005', 1, 'SOUS_ACTIVITE', 'dc000000-0000-4000-8000-000400000011', 'Location salle atelier OP', '[Hôtel B]', 'dc000000-0000-4000-8000-00030000000e', 260000, 'CHEQUE'),
  ('dc000000-0000-4000-8000-000d00000014', 'dc000000-0000-4000-8000-000c00000005', 2, 'SOUS_ACTIVITE', 'dc000000-0000-4000-8000-000400000012', 'Per diem atelier OP', '[RP 2]', 'dc000000-0000-4000-8000-00030000000e', 160000, 'ESPECES'),
  ('dc000000-0000-4000-8000-000d00000015', 'dc000000-0000-4000-8000-000c00000006', 1, 'SOUS_ACTIVITE', 'dc000000-0000-4000-8000-000400000013', 'Sensibilisation des commerçantes', '[Animatrice 1]', 'dc000000-0000-4000-8000-000300000007', 420000, 'ESPECES'),
  ('dc000000-0000-4000-8000-000d00000016', 'dc000000-0000-4000-8000-000c00000006', 2, 'SOUS_ACTIVITE', 'dc000000-0000-4000-8000-000400000014', 'Achat de petit matériel de collecte', '[Animateur 3]', 'dc000000-0000-4000-8000-000300000009', 300000, 'CHEQUE'),
  ('dc000000-0000-4000-8000-000d00000017', 'dc000000-0000-4000-8000-000c00000006', 3, 'SOUS_ACTIVITE', 'dc000000-0000-4000-8000-000400000015', 'Caravane de sensibilisation', '[Animatrice 1]', 'dc000000-0000-4000-8000-000300000007', 340000, 'ESPECES'),
  ('dc000000-0000-4000-8000-000d00000018', 'dc000000-0000-4000-8000-000c00000007', 1, 'SOUS_ACTIVITE', 'dc000000-0000-4000-8000-000400000016', 'Provision [Superviseur 1] · carburant décembre', '[Superviseur 1]', 'dc000000-0000-4000-8000-000300000001', 50000, 'ESPECES'),
  ('dc000000-0000-4000-8000-000d00000019', 'dc000000-0000-4000-8000-000c00000007', 2, 'SOUS_ACTIVITE', 'dc000000-0000-4000-8000-000400000017', 'Provision [Animatrice 12] · réunions des comités', '[Animatrice 12]', 'dc000000-0000-4000-8000-000300000002', 45000, 'ESPECES'),
  ('dc000000-0000-4000-8000-000d0000001a', 'dc000000-0000-4000-8000-000c00000007', 3, 'FACTURE', 'dc000000-0000-4000-8000-000b00000003', 'Règlement [Librairie A] · fournitures parrainage', '[Librairie A]', 'dc000000-0000-4000-8000-000300000003', 687000, 'CHEQUE'),
  ('dc000000-0000-4000-8000-000d0000001b', 'dc000000-0000-4000-8000-000c00000007', 4, 'FACTURE', 'dc000000-0000-4000-8000-000b00000007', 'Règlement [Opérateur télécom] · DFC novembre', '[Opérateur télécom]', 'dc000000-0000-4000-8000-000300000005', 498000, 'VIREMENT');
-- Solde budget avant, figé : montant de la ligne budgétaire moins ce qui a été appelé avant sur la même ligne.
update lignes_appel_fonds l set solde_budget_avant = lb.montant - coalesce((
  select sum(l2.montant) from lignes_appel_fonds l2 join appels_fonds a2 on a2.id = l2.appel_fonds_id
  where l2.ligne_budget_id = l.ligne_budget_id and l2.is_deleted = false and a2.statut <> 'REJETE'
    and (a2.date_appel, l2.ordre) < (a.date_appel, l.ordre)), 0)
from appels_fonds a, lignes_budget_projet lb
where a.id = l.appel_fonds_id and lb.id = l.ligne_budget_id and l.id::text like 'dc000000-%';

-- 10. Étapes des circuits (moteur existant)
insert into etape_demande (type_demande, demande_id, demandeur_id, phase, ordre, role_valideur, libelle, statut, decide_par, decide_le) values
  ('APPEL_DE_FONDS', 'dc000000-0000-4000-8000-000c00000001', 'dc000000-0000-4000-8000-000100000001', 'DEMANDE', 1, 'ROLE_RAF', 'Validation du RAF', 'VALIDEE', 'dc000000-0000-4000-8000-000100000002', (date '2026-11-03' + 2)::timestamp),
  ('APPEL_DE_FONDS', 'dc000000-0000-4000-8000-000c00000001', 'dc000000-0000-4000-8000-000100000001', 'DEMANDE', 2, 'ROLE_RESPONSABLE_PROGRAMMES', 'Validation du responsable des programmes', 'VALIDEE', 'dc000000-0000-4000-8000-000100000003', (date '2026-11-05')::timestamp),
  ('APPEL_DE_FONDS', 'dc000000-0000-4000-8000-000c00000002', 'dc000000-0000-4000-8000-000100000001', 'DEMANDE', 1, 'ROLE_RAF', 'Validation du RAF', 'VALIDEE', 'dc000000-0000-4000-8000-000100000002', (date '2026-11-18' + 2)::timestamp),
  ('APPEL_DE_FONDS', 'dc000000-0000-4000-8000-000c00000002', 'dc000000-0000-4000-8000-000100000001', 'DEMANDE', 2, 'ROLE_RESPONSABLE_PROGRAMMES', 'Validation du responsable des programmes', 'VALIDEE', 'dc000000-0000-4000-8000-000100000003', (date '2026-11-20')::timestamp),
  ('APPEL_DE_FONDS', 'dc000000-0000-4000-8000-000c00000003', 'dc000000-0000-4000-8000-000100000001', 'DEMANDE', 1, 'ROLE_RAF', 'Validation du RAF', 'VALIDEE', 'dc000000-0000-4000-8000-000100000002', (date '2026-11-20' + 2)::timestamp),
  ('APPEL_DE_FONDS', 'dc000000-0000-4000-8000-000c00000003', 'dc000000-0000-4000-8000-000100000001', 'DEMANDE', 2, 'ROLE_RESPONSABLE_PROGRAMMES', 'Validation du responsable des programmes', 'VALIDEE', 'dc000000-0000-4000-8000-000100000003', (date '2026-11-22')::timestamp),
  ('APPEL_DE_FONDS', 'dc000000-0000-4000-8000-000c00000004', 'dc000000-0000-4000-8000-000100000001', 'DEMANDE', 1, 'ROLE_RAF', 'Validation du RAF', 'VALIDEE', 'dc000000-0000-4000-8000-000100000002', ((current_date - 9) + 2)::timestamp),
  ('APPEL_DE_FONDS', 'dc000000-0000-4000-8000-000c00000004', 'dc000000-0000-4000-8000-000100000001', 'DEMANDE', 2, 'ROLE_RESPONSABLE_PROGRAMMES', 'Validation du responsable des programmes', 'VALIDEE', 'dc000000-0000-4000-8000-000100000003', ((current_date - 5))::timestamp),
  ('APPEL_DE_FONDS', 'dc000000-0000-4000-8000-000c00000005', 'dc000000-0000-4000-8000-000100000001', 'DEMANDE', 1, 'ROLE_RAF', 'Validation du RAF', 'VALIDEE', 'dc000000-0000-4000-8000-000100000002', ((current_date - 7) + 2)::timestamp),
  ('APPEL_DE_FONDS', 'dc000000-0000-4000-8000-000c00000005', 'dc000000-0000-4000-8000-000100000001', 'DEMANDE', 2, 'ROLE_RESPONSABLE_PROGRAMMES', 'Validation du responsable des programmes', 'EN_ATTENTE', null, null),
  ('APPEL_DE_FONDS', 'dc000000-0000-4000-8000-000c00000006', 'dc000000-0000-4000-8000-000100000001', 'DEMANDE', 1, 'ROLE_RAF', 'Validation du RAF', 'EN_ATTENTE', null, null),
  ('APPEL_DE_FONDS', 'dc000000-0000-4000-8000-000c00000006', 'dc000000-0000-4000-8000-000100000001', 'DEMANDE', 2, 'ROLE_RESPONSABLE_PROGRAMMES', 'Validation du responsable des programmes', 'EN_ATTENTE', null, null),
  ('ACHAT', 'dc000000-0000-4000-8000-000b00000001', 'dc000000-0000-4000-8000-000100000001', 'BON_COMMANDE', 1, 'ROLE_RAF', 'Vérification du bon de commande par le RAF', 'VALIDEE', 'dc000000-0000-4000-8000-000100000002', ((current_date - 6) - 1)::timestamp),
  ('ACHAT', 'dc000000-0000-4000-8000-000b00000001', 'dc000000-0000-4000-8000-000100000001', 'BON_COMMANDE', 2, 'ROLE_SE', 'Vérification du bon de commande par le Directeur exécutif', 'VALIDEE', 'dc000000-0000-4000-8000-000100000004', ((current_date - 6))::timestamp),
  ('ACHAT', 'dc000000-0000-4000-8000-000b00000002', 'dc000000-0000-4000-8000-000100000001', 'BON_COMMANDE', 1, 'ROLE_RAF', 'Vérification du bon de commande par le RAF', 'VALIDEE', 'dc000000-0000-4000-8000-000100000002', (date '2026-11-30' - 1)::timestamp),
  ('ACHAT', 'dc000000-0000-4000-8000-000b00000002', 'dc000000-0000-4000-8000-000100000001', 'BON_COMMANDE', 2, 'ROLE_SE', 'Vérification du bon de commande par le Directeur exécutif', 'VALIDEE', 'dc000000-0000-4000-8000-000100000004', (date '2026-11-30')::timestamp),
  ('ACHAT', 'dc000000-0000-4000-8000-000b00000003', 'dc000000-0000-4000-8000-000100000001', 'BON_COMMANDE', 1, 'ROLE_RAF', 'Vérification du bon de commande par le RAF', 'VALIDEE', 'dc000000-0000-4000-8000-000100000002', (date '2026-12-08' - 1)::timestamp),
  ('ACHAT', 'dc000000-0000-4000-8000-000b00000003', 'dc000000-0000-4000-8000-000100000001', 'BON_COMMANDE', 2, 'ROLE_SE', 'Vérification du bon de commande par le Directeur exécutif', 'VALIDEE', 'dc000000-0000-4000-8000-000100000004', (date '2026-12-08')::timestamp),
  ('ACHAT', 'dc000000-0000-4000-8000-000b00000004', 'dc000000-0000-4000-8000-000100000001', 'BON_COMMANDE', 1, 'ROLE_RAF', 'Vérification du bon de commande par le RAF', 'VALIDEE', 'dc000000-0000-4000-8000-000100000002', (date '2026-11-24' - 1)::timestamp),
  ('ACHAT', 'dc000000-0000-4000-8000-000b00000004', 'dc000000-0000-4000-8000-000100000001', 'BON_COMMANDE', 2, 'ROLE_SE', 'Vérification du bon de commande par le Directeur exécutif', 'VALIDEE', 'dc000000-0000-4000-8000-000100000004', (date '2026-11-24')::timestamp),
  ('ACHAT', 'dc000000-0000-4000-8000-000b00000005', 'dc000000-0000-4000-8000-000100000001', 'BON_COMMANDE', 1, 'ROLE_RAF', 'Vérification du bon de commande par le RAF', 'VALIDEE', 'dc000000-0000-4000-8000-000100000002', (date '2026-11-12' - 1)::timestamp),
  ('ACHAT', 'dc000000-0000-4000-8000-000b00000005', 'dc000000-0000-4000-8000-000100000001', 'BON_COMMANDE', 2, 'ROLE_SE', 'Vérification du bon de commande par le Directeur exécutif', 'VALIDEE', 'dc000000-0000-4000-8000-000100000004', (date '2026-11-12')::timestamp),
  ('ACHAT', 'dc000000-0000-4000-8000-000b00000006', 'dc000000-0000-4000-8000-000100000001', 'BON_COMMANDE', 1, 'ROLE_RAF', 'Vérification du bon de commande par le RAF', 'VALIDEE', 'dc000000-0000-4000-8000-000100000002', (date '2026-11-10' - 1)::timestamp),
  ('ACHAT', 'dc000000-0000-4000-8000-000b00000006', 'dc000000-0000-4000-8000-000100000001', 'BON_COMMANDE', 2, 'ROLE_SE', 'Vérification du bon de commande par le Directeur exécutif', 'VALIDEE', 'dc000000-0000-4000-8000-000100000004', (date '2026-11-10')::timestamp),
  ('ACHAT', 'dc000000-0000-4000-8000-000b00000007', 'dc000000-0000-4000-8000-000100000001', 'BON_COMMANDE', 1, 'ROLE_RAF', 'Vérification du bon de commande par le RAF', 'VALIDEE', 'dc000000-0000-4000-8000-000100000002', (date '2026-11-03' - 1)::timestamp),
  ('ACHAT', 'dc000000-0000-4000-8000-000b00000007', 'dc000000-0000-4000-8000-000100000001', 'BON_COMMANDE', 2, 'ROLE_SE', 'Vérification du bon de commande par le Directeur exécutif', 'VALIDEE', 'dc000000-0000-4000-8000-000100000004', (date '2026-11-03')::timestamp),
  ('ACHAT', 'dc000000-0000-4000-8000-000700000001', 'dc000000-0000-4000-8000-00010000000a', 'DEMANDE', 1, 'ROLE_RESPONSABLE_PROGRAMMES', 'Validation du responsable des programmes', 'VALIDEE', 'dc000000-0000-4000-8000-000100000003', (current_date - 1)::timestamp),
  ('ACHAT', 'dc000000-0000-4000-8000-000700000001', 'dc000000-0000-4000-8000-00010000000a', 'DEMANDE', 1, 'ROLE_RAF', 'Validation du RAF', 'VALIDEE', 'dc000000-0000-4000-8000-000100000002', (current_date - 1)::timestamp),
  ('MISSION', 'dc000000-0000-4000-8000-000600000001', 'dc000000-0000-4000-8000-000100000007', 'DEMANDE', 1, 'ROLE_RAF', 'Validation du RAF', 'VALIDEE', 'dc000000-0000-4000-8000-000100000002', (current_date - 2)::timestamp),
  ('MISSION', 'dc000000-0000-4000-8000-000600000001', 'dc000000-0000-4000-8000-000100000007', 'DEMANDE', 2, 'ROLE_SE', 'Validation du Directeur exécutif', 'VALIDEE', 'dc000000-0000-4000-8000-000100000004', (current_date - 2)::timestamp);

-- 11. Paiements [Démo] (à justifier sous 14 jours : un en retard, un proche, un dans les délais) et mouvements de sortie liés
insert into decaissements_af (id, ligne_appel_fonds_id, compte_id, date_paiement, mode, reference, paye_par, date_limite_justification, statut, date_justification, justifie_par) values
  ('dc000000-0000-4000-8000-000e00000001', 'dc000000-0000-4000-8000-000d00000001', 'f195bc73-2f7c-4965-91c1-99c0dd4d74d0', date '2026-11-07', 'ESPECES', 'DCH-2026-0301', 'dc000000-0000-4000-8000-000100000001', date '2026-11-07' + 14, 'JUSTIFIE', date '2026-11-12', 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000e00000002', 'dc000000-0000-4000-8000-000d00000002', 'f195bc73-2f7c-4965-91c1-99c0dd4d74d0', date '2026-11-10', 'VIREMENT', 'VIR-2026-1107', 'dc000000-0000-4000-8000-000100000001', date '2026-11-10' + 14, 'JUSTIFIE', date '2026-11-10', 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000e00000003', 'dc000000-0000-4000-8000-000d00000003', 'f195bc73-2f7c-4965-91c1-99c0dd4d74d0', date '2026-11-12', 'ESPECES', 'DCH-2026-0318', 'dc000000-0000-4000-8000-000100000001', date '2026-11-12' + 14, 'JUSTIFIE', date '2026-11-20', 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000e00000004', 'dc000000-0000-4000-8000-000d00000004', 'f195bc73-2f7c-4965-91c1-99c0dd4d74d0', date '2026-11-21', 'ESPECES', 'DCH-2026-0342', 'dc000000-0000-4000-8000-000100000001', date '2026-11-21' + 14, 'JUSTIFIE', date '2026-11-26', 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000e00000005', 'dc000000-0000-4000-8000-000d00000005', 'f195bc73-2f7c-4965-91c1-99c0dd4d74d0', date '2026-11-25', 'ESPECES', 'DCH-2026-0350', 'dc000000-0000-4000-8000-000100000001', date '2026-11-25' + 14, 'JUSTIFIE', date '2026-12-01', 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000e00000006', 'dc000000-0000-4000-8000-000d00000006', 'f195bc73-2f7c-4965-91c1-99c0dd4d74d0', date '2026-11-28', 'CHEQUE', 'Chèque n°5523098', 'dc000000-0000-4000-8000-000100000001', date '2026-11-28' + 14, 'JUSTIFIE', date '2026-11-30', 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000e00000007', 'dc000000-0000-4000-8000-000d00000007', '3c10da1c-0343-49bf-8fb1-437cc0ddaa11', date '2026-11-21', 'ESPECES', 'DCH-2026-0343', 'dc000000-0000-4000-8000-000100000001', date '2026-11-21' + 14, 'PAYE', null, null),
  ('dc000000-0000-4000-8000-000e00000008', 'dc000000-0000-4000-8000-000d00000008', 'bd9af56a-dc5b-4ad2-a6f0-ec9b4f89f7e2', date '2026-11-25', 'CHEQUE', 'Chèque n°4410215', 'dc000000-0000-4000-8000-000100000001', date '2026-11-25' + 14, 'JUSTIFIE', date '2026-11-27', 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000e00000009', 'dc000000-0000-4000-8000-000d00000009', 'bd9af56a-dc5b-4ad2-a6f0-ec9b4f89f7e2', date '2026-11-25', 'CHEQUE', 'Chèque n°4410216', 'dc000000-0000-4000-8000-000100000001', date '2026-11-25' + 14, 'JUSTIFIE', date '2026-11-26', 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000e0000000a', 'dc000000-0000-4000-8000-000d0000000a', 'b04d2560-8ba9-453f-847b-4a97c4a07e02', date '2026-11-22', 'ESPECES', 'DCH-2026-0345', 'dc000000-0000-4000-8000-000100000001', date '2026-11-22' + 14, 'JUSTIFIE', date '2026-11-29', 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000e0000000b', 'dc000000-0000-4000-8000-000d0000000b', 'b04d2560-8ba9-453f-847b-4a97c4a07e02', date '2026-11-25', 'ESPECES', 'DCH-2026-0351', 'dc000000-0000-4000-8000-000100000001', date '2026-11-25' + 14, 'JUSTIFIE', date '2026-12-01', 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000e0000000c', 'dc000000-0000-4000-8000-000d0000000c', 'b04d2560-8ba9-453f-847b-4a97c4a07e02', date '2026-11-26', 'ESPECES', 'DCH-2026-0355', 'dc000000-0000-4000-8000-000100000001', date '2026-11-26' + 14, 'JUSTIFIE', date '2026-12-02', 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000e0000000d', 'dc000000-0000-4000-8000-000d0000000d', 'b04d2560-8ba9-453f-847b-4a97c4a07e02', (current_date - 12), 'ESPECES', 'DCH-2026-0398', 'dc000000-0000-4000-8000-000100000001', (current_date - 12) + 14, 'PAYE', null, null),
  ('dc000000-0000-4000-8000-000e0000000e', 'dc000000-0000-4000-8000-000d0000000e', 'b04d2560-8ba9-453f-847b-4a97c4a07e02', date '2026-11-28', 'CHEQUE', 'Chèque n°3307711', 'dc000000-0000-4000-8000-000100000001', date '2026-11-28' + 14, 'JUSTIFIE', date '2026-12-03', 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000e0000000f', 'dc000000-0000-4000-8000-000d0000000f', 'b04d2560-8ba9-453f-847b-4a97c4a07e02', (current_date - 4), 'ESPECES', 'DCH-2026-0412', 'dc000000-0000-4000-8000-000100000001', (current_date - 4) + 14, 'PAYE', null, null);
insert into mouvements_tresorerie (id, compte_id, date_mouvement, libelle, projet_id, sortie, statut_rapprochement, appel_fonds_id, origine, decaissement_af_id, ligne_budget_id, reference, pointe, releve_id, created_by) values
  ('dc000000-0000-4000-8000-000f00000001', 'f195bc73-2f7c-4965-91c1-99c0dd4d74d0', date '2026-11-07', 'Per diem formation des relais', 'd0000000-0000-4000-8000-000000000224', 640000, 'NON_RAPPROCHE', 'dc000000-0000-4000-8000-000c00000001', 'APPEL_FONDS', 'dc000000-0000-4000-8000-000e00000001', 'dc000000-0000-4000-8000-000300000004', 'DCH-2026-0301', true, '4b96331d-795b-486f-aa43-66cbd817c0a5', 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000f00000002', 'f195bc73-2f7c-4965-91c1-99c0dd4d74d0', date '2026-11-10', 'DFC octobre · [Opérateur télécom]', 'd0000000-0000-4000-8000-000000000224', 493874, 'NON_RAPPROCHE', 'dc000000-0000-4000-8000-000c00000001', 'APPEL_FONDS', 'dc000000-0000-4000-8000-000e00000002', 'dc000000-0000-4000-8000-000300000005', 'VIR-2026-1107', true, '4b96331d-795b-486f-aa43-66cbd817c0a5', 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000f00000003', 'f195bc73-2f7c-4965-91c1-99c0dd4d74d0', date '2026-11-12', 'Provision carburant superviseurs', 'd0000000-0000-4000-8000-000000000224', 150000, 'NON_RAPPROCHE', 'dc000000-0000-4000-8000-000c00000001', 'APPEL_FONDS', 'dc000000-0000-4000-8000-000e00000003', 'dc000000-0000-4000-8000-000300000001', 'DCH-2026-0318', true, '4b96331d-795b-486f-aa43-66cbd817c0a5', 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000f00000004', 'f195bc73-2f7c-4965-91c1-99c0dd4d74d0', date '2026-11-21', 'Réunions des comités', 'd0000000-0000-4000-8000-000000000224', 90000, 'NON_RAPPROCHE', 'dc000000-0000-4000-8000-000c00000001', 'APPEL_FONDS', 'dc000000-0000-4000-8000-000e00000004', 'dc000000-0000-4000-8000-000300000002', 'DCH-2026-0342', true, '4b96331d-795b-486f-aa43-66cbd817c0a5', 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000f00000005', 'f195bc73-2f7c-4965-91c1-99c0dd4d74d0', date '2026-11-25', 'Per diem sensibilisation', 'd0000000-0000-4000-8000-000000000224', 420000, 'NON_RAPPROCHE', 'dc000000-0000-4000-8000-000c00000001', 'APPEL_FONDS', 'dc000000-0000-4000-8000-000e00000005', 'dc000000-0000-4000-8000-000300000004', 'DCH-2026-0350', true, '4b96331d-795b-486f-aa43-66cbd817c0a5', 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000f00000006', 'f195bc73-2f7c-4965-91c1-99c0dd4d74d0', date '2026-11-28', 'Location salle atelier', 'd0000000-0000-4000-8000-000000000224', 446126, 'NON_RAPPROCHE', 'dc000000-0000-4000-8000-000c00000001', 'APPEL_FONDS', 'dc000000-0000-4000-8000-000e00000006', 'dc000000-0000-4000-8000-000300000002', 'Chèque n°5523098', true, '4b96331d-795b-486f-aa43-66cbd817c0a5', 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000f00000007', '3c10da1c-0343-49bf-8fb1-437cc0ddaa11', date '2026-11-21', 'Carburant mission Kolda', 'd0000000-0000-4000-8000-000000000222', 45000, 'PIECE_MANQUANTE', 'dc000000-0000-4000-8000-000c00000002', 'APPEL_FONDS', 'dc000000-0000-4000-8000-000e00000007', 'dc000000-0000-4000-8000-00030000000d', 'DCH-2026-0343', true, 'af5d76e3-2da5-4b2e-a636-de62d0eef724', 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000f00000008', 'bd9af56a-dc5b-4ad2-a6f0-ec9b4f89f7e2', date '2026-11-25', 'Règlement [Quincaillerie G] · petit matériel agricole', 'd0000000-0000-4000-8000-000000000221', 455000, 'RAPPROCHE', 'dc000000-0000-4000-8000-000c00000002', 'APPEL_FONDS', 'dc000000-0000-4000-8000-000e00000008', 'dc000000-0000-4000-8000-00030000000c', 'Chèque n°4410215', true, 'd81b0aaa-6b40-4480-b780-91e8f979e478', 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000f00000009', 'bd9af56a-dc5b-4ad2-a6f0-ec9b4f89f7e2', date '2026-11-25', 'Règlement [Librairie B] · fournitures atelier', 'd0000000-0000-4000-8000-000000000002', 128000, 'RAPPROCHE', 'dc000000-0000-4000-8000-000c00000002', 'APPEL_FONDS', 'dc000000-0000-4000-8000-000e00000009', 'dc000000-0000-4000-8000-00030000000e', 'Chèque n°4410216', true, 'd81b0aaa-6b40-4480-b780-91e8f979e478', 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000f0000000a', 'b04d2560-8ba9-453f-847b-4a97c4a07e02', date '2026-11-22', 'Sensibilisation des vendeuses', 'd0000000-0000-4000-8000-000000000001', 300000, 'RAPPROCHE', 'dc000000-0000-4000-8000-000c00000003', 'APPEL_FONDS', 'dc000000-0000-4000-8000-000e0000000a', 'dc000000-0000-4000-8000-000300000007', 'DCH-2026-0345', true, '0d19d691-1295-493d-b57c-500a0e7feea4', 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000f0000000b', 'b04d2560-8ba9-453f-847b-4a97c4a07e02', date '2026-11-25', 'Collecte marché Boucotte', 'd0000000-0000-4000-8000-000000000001', 380000, 'RAPPROCHE', 'dc000000-0000-4000-8000-000c00000003', 'APPEL_FONDS', 'dc000000-0000-4000-8000-000e0000000b', 'dc000000-0000-4000-8000-000300000008', 'DCH-2026-0351', true, '0d19d691-1295-493d-b57c-500a0e7feea4', 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000f0000000c', 'b04d2560-8ba9-453f-847b-4a97c4a07e02', date '2026-11-26', 'Atelier avec les bouchers', 'd0000000-0000-4000-8000-000000000001', 250000, 'RAPPROCHE', 'dc000000-0000-4000-8000-000c00000003', 'APPEL_FONDS', 'dc000000-0000-4000-8000-000e0000000c', 'dc000000-0000-4000-8000-000300000007', 'DCH-2026-0355', true, '0d19d691-1295-493d-b57c-500a0e7feea4', 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000f0000000d', 'b04d2560-8ba9-453f-847b-4a97c4a07e02', (current_date - 12), 'Visite des points de collecte', 'd0000000-0000-4000-8000-000000000001', 180000, 'NON_RAPPROCHE', 'dc000000-0000-4000-8000-000c00000003', 'APPEL_FONDS', 'dc000000-0000-4000-8000-000e0000000d', 'dc000000-0000-4000-8000-000300000008', 'DCH-2026-0398', false, null, 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000f0000000e', 'b04d2560-8ba9-453f-847b-4a97c4a07e02', date '2026-11-28', 'Achat de brouettes', 'd0000000-0000-4000-8000-000000000001', 600000, 'RAPPROCHE', 'dc000000-0000-4000-8000-000c00000003', 'APPEL_FONDS', 'dc000000-0000-4000-8000-000e0000000e', 'dc000000-0000-4000-8000-000300000009', 'Chèque n°3307711', true, '0d19d691-1295-493d-b57c-500a0e7feea4', 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000f0000000f', 'b04d2560-8ba9-453f-847b-4a97c4a07e02', (current_date - 4), 'Collecte marché Saint-Maur', 'd0000000-0000-4000-8000-000000000001', 410000, 'NON_RAPPROCHE', 'dc000000-0000-4000-8000-000c00000003', 'APPEL_FONDS', 'dc000000-0000-4000-8000-000e0000000f', 'dc000000-0000-4000-8000-000300000008', 'DCH-2026-0412', false, null, 'dc000000-0000-4000-8000-000100000001');
insert into mouvements_tresorerie (id, compte_id, date_mouvement, libelle, projet_id, entree, sortie, statut_rapprochement, origine, reference, motif, pointe, releve_id, mouvement_lie_id, created_by) values
  ('dc000000-0000-4000-8000-000f0000001f', 'f195bc73-2f7c-4965-91c1-99c0dd4d74d0', date '2026-11-05', 'Tranche 1 ChildFund FY27', 'd0000000-0000-4000-8000-000000000224', 18000000, null, 'NON_RAPPROCHE', 'TRANCHE', 'TR-CF-FY27-1', null, true, '4b96331d-795b-486f-aa43-66cbd817c0a5', null, 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000f00000020', 'f195bc73-2f7c-4965-91c1-99c0dd4d74d0', date '2026-11-18', 'Kits scolaires · BC-2026-017', 'd0000000-0000-4000-8000-000000000224', null, 1860000, 'NON_RAPPROCHE', 'AUTRE', 'BC-2026-017', null, true, '4b96331d-795b-486f-aa43-66cbd817c0a5', null, 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000f00000021', 'bd9af56a-dc5b-4ad2-a6f0-ec9b4f89f7e2', date '2026-12-03', 'Cotisations IPRES / CSS de novembre', null, null, 1450000, 'RAPPROCHE', 'CHARGES_SOCIALES', null, null, true, null, null, 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000f00000022', 'b04d2560-8ba9-453f-847b-4a97c4a07e02', date '2026-12-08', 'Remboursement préfinancement vers principal', null, null, 1500000, 'NON_RAPPROCHE', 'VIREMENT', 'Virement n°AE-2026-088', 'Remboursement de préfinancement', false, null, null, 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000f00000023', 'bd9af56a-dc5b-4ad2-a6f0-ec9b4f89f7e2', date '2026-12-08', 'Remboursement préfinancement AECID', null, 1500000, null, 'NON_RAPPROCHE', 'VIREMENT', 'Virement n°AE-2026-088', 'Remboursement de préfinancement', false, null, 'dc000000-0000-4000-8000-000f00000022', 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000f00000024', 'bd9af56a-dc5b-4ad2-a6f0-ec9b4f89f7e2', date '2026-12-10', 'Approvisionnement de la caisse', null, null, 300000, 'NON_RAPPROCHE', 'VIREMENT', 'Chèque n°5523140', 'Approvisionnement de la caisse', false, null, null, 'dc000000-0000-4000-8000-000100000001'),
  ('dc000000-0000-4000-8000-000f00000025', '3c10da1c-0343-49bf-8fb1-437cc0ddaa11', date '2026-12-10', 'Approvisionnement depuis le compte principal', null, 300000, null, 'RAPPROCHE', 'VIREMENT', 'Chèque n°5523140', 'Approvisionnement de la caisse', true, null, 'dc000000-0000-4000-8000-000f00000024', 'dc000000-0000-4000-8000-000100000001');
update mouvements_tresorerie set mouvement_lie_id = 'dc000000-0000-4000-8000-000f00000023' where id = 'dc000000-0000-4000-8000-000f00000022';
update mouvements_tresorerie set mouvement_lie_id = 'dc000000-0000-4000-8000-000f00000025' where id = 'dc000000-0000-4000-8000-000f00000024';

-- 12. Rapprochement ChildFund de novembre : solde au 31/10 2 045 000 F, mouvements de novembre
-- + 18 000 000 - 1 860 000 - 2 240 000 = solde comptable 15 945 000 F ; relevé 15 900 000 F ; écart 45 000 F
-- (frais bancaires présents sur le relevé, absents de la plateforme). Dernier rapprochement validé : 31/10.
update mouvements_tresorerie set is_deleted = true, updated_at = now()
where compte_id = 'f195bc73-2f7c-4965-91c1-99c0dd4d74d0' and date_mouvement between date '2026-11-01' and date '2026-11-30' and id::text not like 'dc000000-%';
update releves_tresorerie set solde = 2045000, solde_comptable = 2045000 where id = '5c7bfc59-be4f-4f0d-bbc2-56810283a4ca';
update releves_tresorerie set solde = 15900000, solde_comptable = 15945000, rapproche = false, rapproche_par = null, date_rapprochement = null where id = '4b96331d-795b-486f-aa43-66cbd817c0a5';
insert into releve_operations (id, releve_id, libelle, date_operation, montant, sens)
values ('dc000000-0000-4000-8000-001000000001', '4b96331d-795b-486f-aa43-66cbd817c0a5', 'Frais bancaires de novembre', date '2026-11-30', 45000, 'SORTIE');

-- 13. Export Sage du 02/12 (trois opérations de novembre déjà exportées)
insert into sage_exports (id, periode, date_export, auteur_id, fichier_nom, nb_operations, montant_total)
values ('dc000000-0000-4000-8000-001100000001', date '2026-11-01', timestamp '2026-12-02 10:00', 'dc000000-0000-4000-8000-000100000001', 'export_sage_2026-11_[Démo].csv', 3, 19133874);
update mouvements_tresorerie set export_sage_id = 'dc000000-0000-4000-8000-001100000001' where id in ('dc000000-0000-4000-8000-000f0000001f', 'dc000000-0000-4000-8000-000f00000001', 'dc000000-0000-4000-8000-000f00000002');

commit;

-- Contrôles attendus : 7 appels, 6 demandes validées à intégrer, 3 lignes à payer, 3 payées à justifier
-- (1 en retard), 12 justifiées, 7 pro forma, 7 bons de commande, écart ChildFund novembre 45 000 F.
select (select count(*) from appels_fonds where id::text like 'dc000000-%') as appels,
       (select count(*) from (
          select a.id from activites a where a.statut_validation = 'VALIDEE_RAF' and a.type_activite = 'SOUS_ACTIVITE' and a.id::text like 'dc000000-%'
            and not exists (select 1 from lignes_appel_fonds l where l.origine_id = a.id and l.is_deleted = false)
          union all select id from missions where id = 'dc000000-0000-4000-8000-000600000001'
          union all select id from acquisitions where id = 'dc000000-0000-4000-8000-000700000001'
          union all select b.id from bons_commande b where b.statut = 'FACTURE' and b.id::text like 'dc000000-%'
            and not exists (select 1 from lignes_appel_fonds l where l.origine_id = b.id and l.is_deleted = false)) x) as a_integrer,
       (select count(*) from lignes_appel_fonds l join appels_fonds a on a.id = l.appel_fonds_id
          where a.statut in ('VALIDE', 'DECAISSE_PARTIEL') and l.is_deleted = false
            and not exists (select 1 from decaissements_af d where d.ligne_appel_fonds_id = l.id)) as a_payer,
       (select count(*) from decaissements_af where id::text like 'dc000000-%' and statut = 'PAYE') as a_justifier,
       (select count(*) from decaissements_af where id::text like 'dc000000-%' and statut = 'PAYE' and date_limite_justification < current_date) as en_retard,
       (select count(*) from decaissements_af where id::text like 'dc000000-%' and statut = 'JUSTIFIE') as justifies,
       (select count(*) from demandes_proforma where id::text like 'dc000000-%') as proforma,
       (select count(*) from bons_commande where id::text like 'dc000000-%') as bons,
       (select total_ttc from bons_commande where numero = 'BC-2026-021') as bc021,
       (select solde_comptable - solde from releves_tresorerie where id = '4b96331d-795b-486f-aa43-66cbd817c0a5') as ecart_childfund,
       (select 2045000 + sum(coalesce(entree, 0) - coalesce(sortie, 0)) from mouvements_tresorerie
          where compte_id = 'f195bc73-2f7c-4965-91c1-99c0dd4d74d0' and is_deleted = false and date_mouvement between date '2026-11-01' and date '2026-11-30') as solde_comptable_calcule,
       (select string_agg(numero || ' : ' || montant::bigint, ', ' order by date_appel) from appels_fonds where id::text like 'dc000000-%') as appels_montants,
       (select string_agg(l.ordre || '=' || l.solde_budget_avant::bigint, ', ' order by l.ordre) from lignes_appel_fonds l where l.appel_fonds_id = 'dc000000-0000-4000-8000-000c00000007') as af007_soldes_avant,
       (select count(*) from user_roles where user_id::text like 'dc000000-%') as roles_demo;
