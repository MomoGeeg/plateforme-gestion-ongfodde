package ong.fodde.modules.projets.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import ong.fodde.modules.projets.entity.StatutProgramme;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class ProgrammeDtos {

    private ProgrammeDtos() {
    }

    /** Création ou modification d'un programme. Les dates sont facultatives, la fin ne précède pas le début. */
    public record ProgrammeRequest(
            @NotBlank @Size(max = 30) String code,
            @NotBlank @Size(max = 300) String titre,
            @Size(max = 120) String domaine,
            @NotNull StatutProgramme statut,
            LocalDate dateDebut,
            LocalDate dateFin) {
    }

    /** Programme avec son budget (somme des projets), son nombre de projets et sa durée en mois. */
    public record ProgrammeResponse(
            UUID id,
            String code,
            String titre,
            String domaine,
            StatutProgramme statut,
            LocalDate dateDebut,
            LocalDate dateFin,
            Integer dureeMois,
            long nombreDeProjets,
            BigDecimal budgetTotal) {
    }
}
