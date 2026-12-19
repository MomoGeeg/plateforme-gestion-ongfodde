# Règles métier de la plateforme FODDE

Une ligne par règle. « Appliqué » dit ce que fait la plateforme au 07/12/2026. Toutes les règles sont **à confirmer avec FODDE** ; une règle confirmée passe à « Confirmée le … par … ».

RP : responsable des programmes. RAF : responsable administratif et financier. DE : Directeur exécutif (rôle `ROLE_SE` dans le code). CP : chargé de programme. RSE : responsable suivi-évaluation.

Les circuits sont paramétrés dans la table `circuit_validation` (script `docs/sql/2026-12-14_circuits_validation.sql`) : une étape se modifie, s'ajoute ou se désactive sans recoder. Une demande garde les étapes connues à sa soumission (table `etape_demande`).

**Moteur et migration des circuits :**
- Le moteur est en place.
- Les circuits ne sont pas encore tous passés sur le moteur : « Appliqué : code » veut dire que la règle est encore écrite dans le service, « moteur » qu'elle est lue dans la table.

## Circuits de validation (double validation systématique, sans seuil)

| N° | Règle | Appliqué | Statut |
|---|---|---|---|
| C1 | Sous-activité : validée par le RP, puis par le RAF. | code | à confirmer avec FODDE |
| C2 | Sous-activité : le RP ou le RAF peut la renvoyer à son auteur avec un motif ; elle repart du début à la nouvelle soumission. | code | à confirmer avec FODDE |
| C3 | Mission : validée par le RAF (équipe et budget), puis toujours par le DE. | code avec seuil de 5 000 000, à migrer | à confirmer avec FODDE |
| C4 | Mission : après validation, la logistique affecte véhicule et chauffeur, puis le comptable débloque les fonds (traitements, pas des validations). | code | à confirmer avec FODDE |
| C5 | Dépense : vérifiée par le RAF, puis toujours validée par le DE. | code avec seuil de 500 000 dans l'écran, à migrer ; le moteur suit chaque changement de statut (soumission, vérification, validation, rejet, annulation) pour « À valider » | à confirmer avec FODDE |
| C6 | Achat : validé par le RP et par le RAF, dans n'importe quel ordre. | code | à confirmer avec FODDE |
| C7 | Achat : le comptable établit le bon de commande (traitement). | code | à confirmer avec FODDE |
| C8 | Achat : le bon de commande est vérifié par le RAF, puis par le DE. | moteur pour les bons de l'espace Comptabilité (ACHAT, phase BON_COMMANDE) ; code pour l'ancien bon des acquisitions | confirmé par FODDE le 19/12/2026 |
| C9 | Réaménagement du budget d'un projet : demandé par le RP, validé par le RAF puis par le DE. | code | à confirmer avec FODDE |
| C10 | Congé : approuvé par le RAF ; le solde annuel est débité à l'approbation. | moteur (circuit CONGE, une étape RAF) | à confirmer avec FODDE |
| C11 | Congé : le RAF peut en enregistrer un pour un employé. | code | à confirmer avec FODDE |
| C12 | Programme : validé par le RAF et par le DE, dans n'importe quel ordre. | code | à confirmer avec FODDE |
| C13 | Appel de fonds : préparé par le comptable, validé par le RAF, puis par le RP. Un renvoi le remet en brouillon. | moteur (circuit APPEL_DE_FONDS) | à confirmer avec FODDE |
| C14 | Justificatif : ne se valide pas. Le justificatif d'une avance est imputé dès son dépôt avec ses pièces ; dépenses et acquisitions joignent leurs pièces (facultatives sous le seuil S2). Pas de circuit JUSTIFICATIF (désactivé le 09/12/2026). | oui | décidé par FODDE le 09/12/2026 |
| C15 | Tout rejet et tout renvoi demandent un motif. | code et moteur | à confirmer avec FODDE |
| C16 | Personne ne valide sa propre demande : son étape est sautée et la demande passe au valideur suivant, ou au DE s'il n'y en a pas. | moteur | à confirmer avec FODDE |
| C17 | Demandes du DE : s'il ne reste aucune étape, contrôle financier par le RAF (vérification du budget et des pièces). | moteur | à confirmer avec FODDE |
| C18 | Un circuit modifié ne s'applique qu'aux demandes soumises après la modification. | moteur | à confirmer avec FODDE |
| C19 | Sans circuit actif pour un type de demande, la soumission est refusée. | moteur | à confirmer avec FODDE |

## Seuils

| N° | Règle | Valeur | Appliqué | Statut |
|---|---|---|---|---|
| S1 | Seuils de validation (mission, dépense, achat) | aucun : double validation systématique ; colonne `seuil_montant` prévue, vide et non lue | moteur | à confirmer avec FODDE |
| S2 | Montant de dépense au-delà duquel une pièce justificative est obligatoire | 100 000 F CFA | code (serveur) | à confirmer avec FODDE |
| S3 | Taux de consommation d'un budget qui déclenche une alerte | 80 % | écran | à confirmer avec FODDE |

## Rôles et responsabilités

| N° | Règle | Appliqué | Statut |
|---|---|---|---|
| R1 | La RAF exerce aussi la fonction RH : elle a tous les droits du rôle RH, qui reste dans la plateforme sans titulaire actif. | oui | à confirmer avec FODDE |
| R2 | Le RP enregistre les bailleurs et les conventions de financement. | oui | à confirmer avec FODDE |
| R3 | Le RP crée les projets et les programmes. | oui | à confirmer avec FODDE |
| R4 | L'équipe d'un projet est constituée par la RAF (fonction RH). | oui | à confirmer avec FODDE |
| R5 | Le comptable et le RAF saisissent les dépenses. | oui | à confirmer avec FODDE |
| R6 | La logistique gère les véhicules, les chauffeurs et le matériel. | oui | à confirmer avec FODDE |
| R7 | L'administrateur gère seulement les comptes utilisateurs. | oui | à confirmer avec FODDE |
| R8 | Le DE consulte et décide, il ne saisit rien. | oui | à confirmer avec FODDE |
| R9 | Tout utilisateur peut demander un achat ; les techniciens, animateurs et superviseurs ne demandent pas de mission. | oui | à confirmer avec FODDE |

## Qui voit quoi

| N° | Donnée | Qui la voit | Appliqué | Statut |
|---|---|---|---|---|
| V1 | Projets | DE, RAF, RP, CP, RSE | oui | à confirmer avec FODDE |
| V2 | Dépenses | comptable, RAF, DE ; chacun les siennes | oui | à confirmer avec FODDE |
| V3 | Suivi budgétaire des projets | comptable, RAF, DE, RP | oui | à confirmer avec FODDE |
| V4 | Budget annuel | RAF, DE | oui | à confirmer avec FODDE |
| V5 | Bailleurs et conventions | RP (saisie), RAF, DE, comptable (lecture) | oui | à confirmer avec FODDE |
| V6 | Fiches employés | RAF, DE, RP, comptable ; chacun la sienne | oui | à confirmer avec FODDE |
| V7 | Contrats | RAF, DE, RP ; l'employé le sien | oui | à confirmer avec FODDE |
| V8 | Évaluations du personnel | RAF, DE, RP ; l'employé la sienne | oui | à confirmer avec FODDE |
| V9 | Congés de tous | RAF, DE, RP ; chacun les siens | oui | à confirmer avec FODDE |
| V10 | Missions de tous | RAF, DE, RP, logistique, comptable ; chacun celles où il figure | oui | à confirmer avec FODDE |
| V11 | Achats de tous | RAF, DE, RP, logistique, comptable ; chacun les siens | oui | à confirmer avec FODDE |
| V12 | Indicateurs | RSE, CP, RP, DE, RAF | oui | à confirmer avec FODDE |
| V13 | Rapports de terrain | RAF, RP, DE, RSE | oui | à confirmer avec FODDE |
| V14 | Contrats, bulletins de salaire et évaluations (documents) | DE et RAF (lecture et dépôt) | oui | à confirmer avec FODDE |
| V15 | Conventions bailleurs (documents) | DE, RAF, RP | oui | à confirmer avec FODDE |
| V16 | Alertes | DE, RAF | oui | à confirmer avec FODDE |

## Ressources humaines (pages RH de la RAF, 09/12/2026)


| N° | Règle | Appliqué | Statut |
|---|---|---|---|
| RH1 | Congé : la demande passe par le moteur, circuit CONGE, une seule étape validée par la RAF. | moteur | à confirmer avec FODDE |
| RH2 | Congé de la RAF : validé par le DE (personne ne valide sa propre demande, repli de la ligne TOUS). | moteur | à confirmer avec FODDE |
| RH3 | Refus d'un congé : motif obligatoire. | moteur | à confirmer avec FODDE |
| RH4 | Jours de congé comptés en jours ouvrés, hors samedis, dimanches et jours fériés (table `jours_feries` ; fêtes musulmanes à dates estimées). | code | à confirmer avec FODDE |
| RH5 | Solde annuel : acquis enregistré par employé et par année (30 jours par défaut) ; pris = congés annuels approuvés de l'année ; restant = acquis moins pris. Seuls les congés annuels entament le solde. | code | à confirmer avec FODDE |
| RH6 | Report des congés non pris d'une année sur l'autre : plafond `plafond_report_conges` (paramètres), vide pour l'instant, règle à définir. | non appliqué | à confirmer avec FODDE |
| RH7 | Affectation à un projet : tout employé actif, RP compris ; dates de début et de fin comprises dans la période du projet ; fin après début. | code | à confirmer avec FODDE |
| RH8 | Un employé n'est pas affecté deux fois au même projet sur des périodes qui se chevauchent. | code | à confirmer avec FODDE |
| RH9 | Une affectation peut dépasser la fin du contrat : enregistrée, signalée en moutarde. | code (affichage à l'écran) | à confirmer avec FODDE |
| RH10 | Évaluation « en retard » : date prévue dépassée et évaluation non réalisée ; calculé, jamais saisi. | code | à confirmer avec FODDE |
| RH11 | Dossier incomplet : fiche active sans contrat actif, ou contrat actif avec un salaire à 0. Pièces manquantes non suivies. | code | à confirmer avec FODDE |
| RH12 | En poste et En congé : une fiche active est « en congé » si un congé approuvé couvre le jour ; sinon « en poste ». Même calcul sur l'accueil RAF, Employés et Congés. | code (calcul partagé `EffectifRH`) | à confirmer avec FODDE |

## Présences (pages Présences de la RAF, 11/12/2026)

| N° | Règle | Appliqué | Statut |
|---|---|---|---|
| PR1 | Statut du jour calculé, jamais saisi, dans cet ordre : Justifié (congé approuvé ou ordre de mission validé couvrant la date) ; Absent (aucun pointage) ; En retard (arrivée après heure d'entrée + tolérance) ; À l'heure sinon. Week-ends, jours fériés, jours à venir et jours avant l'embauche ne comptent pas. | code (`PresenceCalcul`) | à confirmer avec FODDE |
| PR2 | Horaires : entrée 08:00, tolérance 15 min, départ 17:15 (paramètres `presence_*`). L'écart d'un retard se compte depuis l'heure d'entrée (08:31 = +31 min). | code | à confirmer avec FODDE |
| PR3 | Ordre de mission validé : statut VALIDEE, PRETE (ou VALIDEE_RAF, ancien circuit). La mission couvre son équipe ; sans équipe, le demandeur. Motif affiché « Mission · OM-AAAA-NNN ». | code | à confirmer avec FODDE |
| PR4 | Retard « justifié » : seulement si une permission validée couvre l'heure. Aucune permission horaire n'existe encore : tout retard est « Justifié : Non » pour l'instant. | code (provisoire) | **à confirmer** |
| PR5 | Ponctualité = jours à l'heure / jours présents ; « - » sans aucun jour de présence. Moyenne FODDE : même calcul sur toutes les fiches actives du mois. | code | à confirmer avec FODDE |
| PR6 | Employé « À suivre » : au moins 4 retards ou au moins 2 absences non justifiées dans le mois (paramètres `presence_seuil_retards`, `presence_seuil_absences`) ; « Absent tout le mois » sans aucun jour de présence et avec au moins une absence non justifiée (un mois entièrement justifié reste « Normal ») ; sinon « Normal ». | code | à confirmer avec FODDE |
| PR7 | Pointages : une ligne par employé et par jour ; un réimport met la ligne à jour ; aucune suppression ; chaque modification est gardée dans `pointages_historique`. Source : IMPORT, CORRECTION_RAF, POINTEUSE (branchement futur). Relevés → première arrivée, dernier départ (`ReleveHoraireService`). | code et base | à confirmer avec FODDE |
| PR8 | Clôture du mois : RAF seulement, mois terminé seulement. Ensuite, aucun pointage, congé ni ordre de mission touchant ce mois ne peut être créé, validé ou modifié (erreur explicite de l'API). | code (`VerrouPresences`) | à confirmer avec FODDE |
| PR9 | Import : modèle Excel (matricule, date, heure d'arrivée, heure de départ). Lignes refusées : matricule inconnu ou employé sans compte, date invalide ou à venir, jour non ouvré, mois clôturé, heure invalide, départ avant l'arrivée, doublon dans le fichier. | code | à confirmer avec FODDE |
| PR10 | Seuls les employés actifs reliés à un compte utilisateur figurent dans les présences (liste, récapitulatif, fiche, import). Les employés sans compte ne sont pas suivis pour l'instant. | code | validé par FODDE (11/12/2026) |
| PR11 | Ma présence : chaque utilisateur relié à une fiche active voit sa propre fiche de présence et peut justifier une absence ou un retard passé : motif obligatoire, document facultatif (PDF, JPG ou PNG, 10 Mo). Un seul justificatif en attente ou validé par jour ; après un refus, un nouveau dépôt est possible. | code | validé par FODDE (11/12/2026) |
| PR12 | Le justificatif suit le circuit PRESENCE du moteur : la RAF valide ; pour la RAF elle-même, la ligne de repli (Directeur exécutif). Validé : une absence devient « Justifié » avec le motif déposé, un retard passe à « Justifié : Oui ». Refusé : le jour reste « Non » et le motif du refus est affiché. | code | validé par FODDE (11/12/2026) |
| PR13 | Un retard justifié reste compté dans la ponctualité mais ne compte plus pour le seuil « à suivre ». | code | à confirmer avec FODDE |
| PR14 | Dépôt, validation et refus d'un justificatif sont possibles tant que le mois n'est pas clôturé. | code | à confirmer avec FODDE |

## Comptabilité (espace du comptable, 19/12/2026)

La comptabilité reste dans Sage : la plateforme gère les opérations et produit un fichier d'export.

| N° | Règle | Appliqué | Statut |
|---|---|---|---|
| CO1 | Un appel de fonds ne reprend que des demandes validées portant une ligne budgétaire : sous-activités validées par le RAF, missions validées, achats approuvés sans pro forma, factures de bons de commande. | code | à confirmer avec FODDE |
| CO2 | Une seule banque par appel de fonds : le compte du bailleur de la convention, sinon le compte principal. | code | à confirmer avec FODDE |
| CO3 | Numéro unique et séquentiel par compte et par exercice : « ChildFund N°007-FY27 » (exercice juillet-juin pour ChildFund, année civile ailleurs). | code | à confirmer avec FODDE |
| CO4 | Un appel ne se modifie qu'en brouillon. Le solde de la ligne budgétaire est affiché avant et après ; alerte sous 20 % de la ligne (parametres_financiers.seuil_solde_budget_pct). | code | à confirmer avec FODDE |
| CO5 | Payer une ligne crée la sortie de trésorerie et ouvre un délai de justification de 14 jours (delai_justification_jours). | code | à confirmer avec FODDE |
| CO6 | Pro forma : l'offre retenue doit être motivée si elle n'est pas la moins disante. | code | à confirmer avec FODDE |
| CO7 | Bon de commande : émis après le RAF puis le DE ; livré, puis facturé (la facture devient une demande à intégrer), puis payé. | moteur et code | à confirmer avec FODDE |
| CO8 | Virement interne : deux mouvements liés ; comptes différents, solde suffisant, plafond de la caisse respecté. | code | à confirmer avec FODDE |
| CO9 | Rapprochement : validable seulement si l'écart est nul et tous les mouvements du mois pointés ; aucun mouvement ne se saisit ensuite dans une période rapprochée. | code | à confirmer avec FODDE |
| CO10 | Export Sage : sans compte Sage, non exportable ; sans justificatif, exportable mais signalé ; déjà exporté, exclu. Format d'import Sage à confirmer (CSV générique en attendant). | code | à confirmer avec FODDE |
| CO11 | Sur les documents de FODDE, l'appel de fonds est signé par la Directrice exécutive et la RAF. | non | à confirmer avec FODDE |
