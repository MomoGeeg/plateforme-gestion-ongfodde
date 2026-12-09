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
| C8 | Achat : le bon de commande est vérifié par le RAF, puis par le DE. | code (RAF et DE dans n'importe quel ordre), à migrer | à confirmer avec FODDE |
| C9 | Réaménagement du budget d'un projet : demandé par le RP, validé par le RAF puis par le DE. | code | à confirmer avec FODDE |
| C10 | Congé : approuvé par le RAF ; le solde annuel est débité à l'approbation. | code : étape RH puis RAF, faites toutes deux par la RAF | à confirmer avec FODDE |
| C11 | Congé : le RAF peut en enregistrer un pour un employé. | code | à confirmer avec FODDE |
| C12 | Programme : validé par le RAF et par le DE, dans n'importe quel ordre. | code | à confirmer avec FODDE |
| C13 | Appel de fonds : validé par le RAF, puis par le RP. | non : module à construire | à confirmer avec FODDE |
| C14 | Justificatif : ne se valide pas. Le justificatif d'une avance est imputé dès son dépôt avec ses pièces ; dépenses et acquisitions joignent leurs pièces (facultatives sous le seuil S2). Pas de circuit JUSTIFICATIF (désactivé le 09/12/2026). | oui | décidé par FODDE le 09/12/2026 |
| C15 | Tout rejet et tout renvoi demandent un motif. | code et moteur | à confirmer avec FODDE |
| C16 | Personne ne valide sa propre demande : son étape est sautée et la demande passe au valideur suivant, ou au DE s'il n'y en a pas. | moteur ; congés : code | à confirmer avec FODDE |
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
