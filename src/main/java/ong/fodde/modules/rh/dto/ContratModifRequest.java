package ong.fodde.modules.rh.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;

public record ContratModifRequest(
        @NotNull(message = "La date de début est obligatoire")
        LocalDate dateDebut,

        LocalDate dateFin,

        String poste
) {
}
