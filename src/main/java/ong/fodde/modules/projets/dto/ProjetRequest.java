package ong.fodde.modules.projets.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import ong.fodde.modules.projets.entity.Devise;

/**
 * Fiche d'un projet. Le budget total n'est plus saisi : c'est la somme du budget prévisionnel.
 */
public record ProjetRequest(
    /** Facultatif : attribué automatiquement (PROJ-AAAA-NNN) s'il est vide. */
    String code,

    @NotBlank(message = "Le titre du projet est obligatoire")
    String titre,

    String description,

    String objectifGeneral,

    String zoneGeographique,

    @NotNull(message = "La date de début est obligatoire")
    LocalDate dateDebut,

    @NotNull(message = "La date de fin est obligatoire")
    LocalDate dateFin,

    Devise devise,

    /** Responsable du projet (compte) ; par défaut, la personne qui crée le projet. */
    UUID responsableId,

    /** Chef de projet (compte, en général un chargé de programme). */
    UUID chefProjetId,

    /** Membres de l'équipe (comptes) ; le chef de projet la constitue ensuite depuis la fiche. */
    List<UUID> equipeIds,

    /** Bailleur de fonds (nom) : obligatoire à la création, créé s'il n'est pas encore enregistré. */
    String bailleur,

    /** Budget du projet : saisi une seule fois par le RP à la création. */
    BigDecimal budgetTotal,

    /** Résultats attendus saisis à la création (libellés). */
    List<String> resultats,

    /** Répartition du budget en rubriques (facultative à la création). */
    RepartitionBudget repartition,

    /** Sigle et pays du bailleur, demandés seulement quand il n'est pas encore enregistré. */
    String bailleurSigle,
    String bailleurPays,

    /** Intermédiaire par lequel le bailleur finance le projet (facultatif). */
    String bailleurIntermediaire,

    /** Axe programmatique du PTA (facultatif côté API, demandé dans le formulaire). */
    String axeProgrammatique,

    /** Programme du projet : obligatoire, modifiable. */
    UUID programmeId,

    /** Convention de financement du bailleur : numéro, montant, format de rapport. */
    String numeroConvention,
    BigDecimal montantConvention,
    String formatRapport,

    /** Localités bénéficiaires. */
    List<String> localites,

    /** Lignes du budget du projet (Personnel, Activités terrain, Équipements, Fonctionnement). */
    List<LigneBudgetSaisie> lignesBudget,

    /** Objectifs du projet, chacun avec ses indicateurs. */
    List<ObjectifSaisi> objectifs,

    /** Vrai : brouillon (seuls le programme, le nom et les dates sont exigés). */
    Boolean brouillon
) {
    public record LigneBudgetSaisie(String categorie, BigDecimal montant) {
    }

    public record IndicateurSaisi(String libelle, String unite, BigDecimal reference, BigDecimal cible) {
    }

    public record ObjectifSaisi(String libelle, List<IndicateurSaisi> indicateurs) {
    }

    /** Fiche sans les champs du formulaire « Nouveau projet » (programme, convention, objectifs). */
    public ProjetRequest(String code, String titre, String description, String objectifGeneral,
                         String zoneGeographique, LocalDate dateDebut, LocalDate dateFin, Devise devise,
                         UUID responsableId, UUID chefProjetId, List<UUID> equipeIds, String bailleur,
                         BigDecimal budgetTotal, List<String> resultats, RepartitionBudget repartition,
                         String bailleurSigle, String bailleurPays, String bailleurIntermediaire,
                         String axeProgrammatique) {
        this(code, titre, description, objectifGeneral, zoneGeographique, dateDebut, dateFin, devise,
                responsableId, chefProjetId, equipeIds, bailleur, budgetTotal, resultats, repartition,
                bailleurSigle, bailleurPays, bailleurIntermediaire, axeProgrammatique,
                null, null, null, null, null, null, null, null);
    }

    /** Fiche sans répartition du budget. */
    public ProjetRequest(String code, String titre, String description, String objectifGeneral,
                         String zoneGeographique, LocalDate dateDebut, LocalDate dateFin, Devise devise,
                         UUID responsableId, UUID chefProjetId, List<UUID> equipeIds, String bailleur,
                         BigDecimal budgetTotal, List<String> resultats) {
        this(code, titre, description, objectifGeneral, zoneGeographique, dateDebut, dateFin, devise,
                responsableId, chefProjetId, equipeIds, bailleur, budgetTotal, resultats, null, null, null, null, null,
                null, null, null, null, null, null, null, null);
    }


    /** Compatibilité : fiche sans bailleur (modification d'un projet existant). */
    public ProjetRequest(String code, String titre, String description, String objectifGeneral,
                         String zoneGeographique, LocalDate dateDebut, LocalDate dateFin, Devise devise,
                         UUID responsableId, UUID chefProjetId, List<UUID> equipeIds) {
        this(code, titre, description, objectifGeneral, zoneGeographique, dateDebut, dateFin, devise,
                responsableId, chefProjetId, equipeIds, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null);
    }
}
