package ong.fodde.modules.projets.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Fiche de pilotage d'un programme : avancement, résultats, financements et rapports bailleurs. */
public final class ProgrammePilotageDtos {

    private ProgrammePilotageDtos() {
    }

    public record PilotageResponse(
            List<MoisAvancement> avancementMensuel,
            List<ResultatObjectif> resultats,
            List<FinancementBailleur> financements,
            List<TrancheResponse> tranches,
            List<RapportBailleurResponse> rapports,
            List<String> aTraiter) {
    }

    public record MoisAvancement(LocalDate mois, BigDecimal reel, BigDecimal attendu) {
    }

    public record ResultatObjectif(Integer objectifOrdre, String objectifLibelle, String libelle, String unite,
                                   BigDecimal cible,
                                   BigDecimal atteint, boolean verifieSe) {
    }

    public record FinancementBailleur(UUID bailleurId, String bailleur, BigDecimal montantFinance,
                                      BigDecimal depense) {
    }

    public record TrancheResponse(UUID bailleurId, String bailleur, Integer numero, BigDecimal montant,
                                  LocalDate datePrevue, boolean recue) {
    }

    public record RapportBailleurResponse(UUID id, UUID bailleurId, String bailleur, String libelle,
                                          LocalDate echeance, String statut) {
    }
}
