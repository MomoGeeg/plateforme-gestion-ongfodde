package ong.fodde.modules.projets.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Données de la fiche projet (vue pilotage), lues depuis les tables du projet. */
public final class ProjetPilotageDtos {

    private ProjetPilotageDtos() {
    }

    public record ProjetPilotageResponse(
            List<MoisAvancement> avancementMensuel,
            List<IndicateurPilotage> indicateurs,
            SousActivitesResume sousActivites,
            BeneficiairesResume beneficiaires,
            List<LocaliteBeneficiaires> localites,
            List<LigneBudgetPilotage> budget,
            long mesuresEnAttente) {
    }

    public record MoisAvancement(LocalDate mois, BigDecimal reel, BigDecimal attendu) {
    }

    /** La valeur atteinte est la dernière mesure vérifiée par le S&E. */
    public record IndicateurPilotage(UUID id, String code, String libelle, String unite, BigDecimal cible,
            BigDecimal atteint, LocalDate derniereMesureVerifiee) {
    }

    public record SousActivitesResume(long total, long realisees, long aValider) {
    }

    public record BeneficiairesResume(long participants, long femmes) {
    }

    public record LocaliteBeneficiaires(UUID perimetreId, String nom, String typeLieu, long participants,
            long femmes) {
    }

    public record LigneBudgetPilotage(String code, String intitule, BigDecimal prevu, BigDecimal engage,
            BigDecimal depense) {
    }
}
