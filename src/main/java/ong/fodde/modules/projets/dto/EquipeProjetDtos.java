package ong.fodde.modules.projets.dto;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import ong.fodde.modules.projets.entity.FonctionEquipe;
import ong.fodde.modules.rh.entity.Pole;

public final class EquipeProjetDtos {

    private EquipeProjetDtos() {
    }

    public record MembreEquipe(UUID employeId, String matricule, String nom, String prenom,
                               String poste, Pole pole, FonctionEquipe fonction) {
    }

    public record CandidatEquipe(UUID employeId, String matricule, String nom, String prenom,
                                 String poste, Pole pole) {
    }

    public record AjoutMembre(
            @NotNull(message = "L'employé est obligatoire") UUID employeId,
            @NotNull(message = "La fonction est obligatoire") FonctionEquipe fonction) {
    }
}
