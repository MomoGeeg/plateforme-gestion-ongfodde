package ong.fodde.modules.projets.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import ong.fodde.modules.projets.entity.StatutProgramme;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class ProgrammeDtos {

    private ProgrammeDtos() {
    }

    /** Une ligne de financement : bailleur (vide pour les fonds propres), convention, montant, format de rapport. */
    public record FinancementRequest(
            UUID bailleurId,
            @Size(max = 100) String numeroConvention,
            @NotNull @DecimalMin("0") BigDecimal montant,
            @Size(max = 200) String formatRapport) {
    }

    public record FinancementResponse(
            UUID id,
            UUID bailleurId,
            String numeroConvention,
            BigDecimal montant,
            String formatRapport) {
    }

    /** Fiche programme (maquette RP_ProgrammeFiche). */
    public record ProgrammeRequest(
            @NotBlank @Size(max = 30) String code,
            @NotBlank @Size(max = 300) String titre,
            String description,
            @NotBlank String objectifGeneral,
            @NotNull List<String> domaines,
            @NotNull List<String> objectifs,
            List<String> zones,
            @Valid List<FinancementRequest> financements,
            @NotNull UUID coordinateurId,
            @NotNull StatutProgramme statut,
            LocalDate dateDebut,
            LocalDate dateFin) {
    }

    /** Programme avec ses rubriques, son budget (somme des projets), son nombre de projets et sa durée en mois. */
    public record ProgrammeResponse(
            UUID id,
            String code,
            String titre,
            String description,
            String objectifGeneral,
            List<String> domaines,
            List<String> objectifs,
            List<String> zones,
            List<FinancementResponse> financements,
            BigDecimal montantFinance,
            UUID coordinateurId,
            StatutProgramme statut,
            LocalDate dateDebut,
            LocalDate dateFin,
            Integer dureeMois,
            long nombreDeProjets,
            BigDecimal budgetTotal) {
    }
}
