package ong.fodde.modules.financier.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Suivi budgétaire : liste des budgets des projets et fiche budget d'un projet.
 * Un montant null signifie « aucune donnée en base » (affiché « - »), distinct de zéro.
 */
public final class SuiviBudgetaireDtos {

    private SuiviBudgetaireDtos() {
    }

    /** Une ligne de la liste « Budgets des projets ». */
    public record BudgetProjetLigne(
            UUID projetId,
            String code,
            String titre,
            String statut,
            UUID programmeId,
            String programmeCode,
            String programmeTitre,
            List<String> bailleurs,
            LocalDate dateFin,
            BigDecimal budget,
            BigDecimal recu,
            BigDecimal depense,
            BigDecimal debloqueNonJustifie,
            LocalDate debloqueDepuis,
            BigDecimal avancement) {
    }

    /** Convention de financement affichée sous le titre de la fiche. */
    public record ConventionResume(
            UUID id,
            String bailleurNom,
            String reference,
            LocalDate dateDebut,
            LocalDate dateFin,
            BigDecimal tauxFraisGestion) {
    }

    /** Ligne budgétaire : initial, réaménagements validés, révisé, engagé (en cours + payé), reste. */
    public record LigneSuivi(
            UUID id,
            String code,
            String intitule,
            String categorie,
            Integer exercice,
            BigDecimal initial,
            BigDecimal reamenagements,
            BigDecimal revise,
            BigDecimal engage,
            BigDecimal reste,
            BigDecimal enCoursDeReamenagement) {
    }

    public record ReamenagementResume(
            UUID id,
            UUID ligneOrigineId,
            UUID ligneDestinationId,
            BigDecimal montant,
            String justification,
            String statut,
            String motifRenvoi,
            UUID proposePar,
            LocalDateTime dateProposition,
            UUID valideRafPar,
            LocalDateTime dateValideRaf,
            UUID valideDePar,
            LocalDateTime dateValideDe,
            UUID renvoyePar,
            LocalDateTime dateRenvoi,
            String accordBailleurNom) {
    }

    public record FicheBudget(
            UUID projetId,
            String code,
            String titre,
            LocalDate dateDebut,
            LocalDate dateFin,
            ConventionResume convention,
            List<LigneSuivi> lignes,
            List<ReamenagementResume> reamenagements) {
    }

    public record ReamenagementRequest(
            UUID ligneOrigineId,
            UUID ligneDestinationId,
            BigDecimal montant,
            String justification) {
    }

    public record RenvoiRequest(String motif) {
    }
}
