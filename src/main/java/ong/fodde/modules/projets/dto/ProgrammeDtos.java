package ong.fodde.modules.projets.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import ong.fodde.modules.projets.entity.StatutProgramme;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class ProgrammeDtos {

    private ProgrammeDtos() {
    }

    /** Convention d'un projet du programme : bailleur, numéro, montant, format de rapport. */
    public record FinancementResponse(
            UUID id,
            UUID bailleurId,
            String numeroConvention,
            BigDecimal montant,
            String formatRapport) {
    }

    /** Fiche programme (maquette « Nouveau programme ») : sans bailleur ni budget. */
    public record ProgrammeRequest(
            @NotBlank @Size(max = 300) String titre,
            String description,
            @NotBlank String objectifGeneral,
            @NotNull List<String> domaines,
            @NotNull List<String> objectifs,
            List<String> zones,
            @NotNull UUID coordinateurId,
            @NotNull LocalDate dateDebut,
            @NotNull LocalDate dateFin,
            StatutProgramme statut) {
    }

    /**
     * Programme avec son nombre de projets, sa durée en mois et son budget (somme des projets).
     * « financements » : conventions de ses projets ; le programme n'en a pas en propre.
     */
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
            boolean valideRaf,
            boolean valideSe,
            long nombreDeProjets,
            BigDecimal budgetTotal) {
    }
}
