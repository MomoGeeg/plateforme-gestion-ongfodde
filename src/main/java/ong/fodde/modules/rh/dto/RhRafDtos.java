package ong.fodde.modules.rh.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** Réponses et requêtes des pages Ressources humaines de la RAF (/api/rh). */
public final class RhRafDtos {

    private RhRafDtos() {
    }

    // ── Employés ────────────────────────────────────────────────────────────

    public record EmployesTableau(LocalDate aujourdhui, KpiEmployes kpi, List<LigneEmploye> employes) {
    }

    /** retourAvant : lendemain de la fin du congé le plus tardif parmi les personnes en congé. */
    public record KpiEmployes(int enPoste, int dossiers, int enConge, LocalDate retourAvant,
                              int finsContrat, int incomplets) {
    }

    /** statut : EN_POSTE, EN_CONGE, SUSPENDU ou SORTI. typeContrat : CDI, CDD, CONSULTANT… */
    public record LigneEmploye(UUID id, String nom, String prenom, String poste, String service,
                               List<String> projets, String typeContrat, LocalDate finContrat, String statut) {
    }

    // ── Équipes projets ─────────────────────────────────────────────────────

    public record GroupeProgramme(UUID id, String code, String titre, List<ProjetEquipe> projets) {
    }

    /** alerte : au moins un contrat de l'équipe finit avant la fin du projet. */
    public record ProjetEquipe(UUID id, String nom, String bailleur, int membres, boolean alerte) {
    }

    public record EquipeDetail(UUID projetId, String nom, String bailleur, LocalDate debut, LocalDate fin,
                               LocalDate aujourdhui, int membres, int contratsAvantFin,
                               List<Affectation> affectations) {
    }

    public record Affectation(UUID id, UUID employeId, String nom, String prenom, String poste,
                              LocalDate debut, LocalDate fin, String typeContrat, LocalDate finContrat) {
    }

    public record Affectables(List<EmployeAffectable> employes, List<String> postes) {
    }

    public record EmployeAffectable(UUID id, String nom, String prenom, String poste,
                                    String typeContrat, LocalDate finContrat) {
    }

    public record AffectationRequete(
            UUID employeId,
            @NotBlank(message = "Le poste sur le projet est obligatoire") String poste,
            @NotNull(message = "La date de début est obligatoire") LocalDate dateDebut,
            LocalDate dateFin) {
    }

    // ── Congés ──────────────────────────────────────────────────────────────

    public record CongesTableau(LocalDate aujourdhui, int annee, KpiConges kpi, List<DemandeAValider> aValider,
                                Calendrier calendrier, List<SoldeEmploye> soldes) {
    }

    /** joursRestants : somme des restants de l'année des employés actifs ; employes15 : restant ≥ 15 j. */
    public record KpiConges(int aValider, Integer plusAncienneJours, int enConge, int actifs,
                            LocalDate semaineDu, LocalDate semaineAu, int absentsSemaine, int dontAValider,
                            BigDecimal joursRestants, int employes15) {
    }

    /**
     * soldeApres : restant de l'année après ce congé (congés annuels seulement, sinon vide).
     * chevauchements : autres personnes absentes sur la période ; finContrat : fin de contrat avant le retour.
     * peutDecider : la personne connectée est celle qu'attend l'étape du circuit.
     */
    public record DemandeAValider(UUID id, UUID employeId, String nom, String prenom, String poste, String type,
                                  LocalDate debut, LocalDate fin, int nbJours, BigDecimal soldeApres,
                                  List<String> chevauchements, LocalDate finContrat, boolean peutDecider) {
    }

    public record Calendrier(int annee, int mois, List<JourCalendrier> jours, List<LigneCalendrier> lignes) {
    }

    public record JourCalendrier(LocalDate date, boolean weekEnd, boolean ferie) {
    }

    public record LigneCalendrier(UUID employeId, String nom, String prenom, List<Absence> absences) {
    }

    public record Absence(UUID id, String type, LocalDate debut, LocalDate fin, boolean aValider) {
    }

    public record SoldeEmploye(UUID employeId, String nom, String prenom, BigDecimal acquis, BigDecimal pris,
                               BigDecimal restant, LocalDate prochainConge, boolean prochainAValider) {
    }

    // ── Évaluations ─────────────────────────────────────────────────────────

    public record EvaluationsTableau(LocalDate aujourdhui, List<Integer> annees, Campagne campagne, KpiEvaluations kpi,
                                     List<AvancementService> services, List<LigneEvaluation> evaluations,
                                     List<Evaluateur> evaluateurs) {
    }

    public record Campagne(UUID id, int annee, LocalDate dateCloture) {
    }

    public record KpiEvaluations(int prevues, int realisees, int enRetard, BigDecimal moyenne, int notees) {
    }

    public record AvancementService(String service, int realisees, int prevues) {
    }

    /** statut : A_PLANIFIER, PLANIFIEE, EN_RETARD (calculé) ou REALISEE. */
    public record LigneEvaluation(UUID id, UUID employeId, String nom, String prenom, String poste,
                                  UUID evaluateurId, String evaluateur, LocalDate datePrevue, String statut,
                                  BigDecimal note) {
    }

    public record Evaluateur(UUID id, String nom) {
    }

    public record NouvelleCampagne(
            @NotNull(message = "L'année est obligatoire") Integer annee,
            @NotNull(message = "La date de clôture est obligatoire") LocalDate dateCloture) {
    }

    public record Planification(
            @NotNull(message = "La date prévue est obligatoire") LocalDate datePrevue,
            @NotNull(message = "L'évaluateur est obligatoire") UUID evaluateurId) {
    }

    public record Realisation(
            @NotNull(message = "La note est obligatoire")
            @DecimalMin(value = "0", message = "La note va de 0 à 5")
            @DecimalMax(value = "5", message = "La note va de 0 à 5") BigDecimal note,
            LocalDate dateEvaluation,
            String commentaires) {
    }
}
