package ong.fodde.modules.projets.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import ong.fodde.modules.projets.entity.Devise;
import ong.fodde.modules.projets.entity.StatutProjet;

public record ProjetResponse(
    UUID id,
    String code,
    String titre,
    String description,
    String objectifGeneral,
    String zoneGeographique,
    LocalDate dateDebut,
    LocalDate dateFin,
    BigDecimal budgetTotal,
    Devise devise,
    StatutProjet statut,
    UUID responsableId,
    LocalDateTime createdAt,
    String responsableNom,
    UUID chefProjetId,
    String chefProjetNom,
    String motifRenvoi,
    /** Bailleur(s) de fonds, séparés par une virgule. */
    String bailleur,
    /** Intermédiaire du bailleur, facultatif. */
    String bailleurIntermediaire,
    /** Axe programmatique du PTA. */
    String axeProgrammatique,
    /** Dépenses validées imputées au projet, déduites du budget. */
    BigDecimal montantDepense,
    BigDecimal budgetRestant,
    /** Rubriques du budget. */
    BigDecimal budgetSalaires,
    BigDecimal budgetActivites,
    BigDecimal budgetAchats,
    BigDecimal budgetCarburant,
    /** Somme des rubriques, plafond des rubriques (90 % du budget) et réserve pour imprévus (10 %). */
    BigDecimal budgetReparti,
    BigDecimal plafondRubriques,
    BigDecimal reserveImprevus,
    /** Programme de rattachement, vide si le projet n'est pas rattaché. */
    UUID programmeId
) {}
