package ong.fodde.modules.rh.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotNull;

/** Présences de la RAF : liste du jour, récapitulatif du mois, fiche de l'employé, import. */
public final class PresenceDtos {

    private PresenceDtos() {
    }

    /** À l'heure, en retard, absent (non justifié), justifié (congé, mission). */
    public enum StatutPresence { A_L_HEURE, EN_RETARD, ABSENT, JUSTIFIE }

    /** À suivre, absent tout le mois, normal. */
    public enum Suivi { A_SUIVRE, ABSENT_TOUT_LE_MOIS, NORMAL }

    public record Horaires(LocalTime entree, int toleranceMin, LocalTime depart) {
    }

    public record Seuils(int retards, int absences) {
    }

    public record EmployePresence(UUID id, String matricule, String nom, String prenom, String poste,
                                  String service, String site) {
    }

    // ── Liste du jour ────────────────────────────────────────────────────

    /** Jour non ouvré (week-end, férié) : statut null et motif « Week-end » ou le nom du férié. */
    public record LigneJour(EmployePresence employe, LocalTime arrivee, LocalTime depart, Integer ecartMin,
                            StatutPresence statut, String motif) {
    }

    public record ListeJour(LocalDate date, boolean ouvre, String nonOuvre, Horaires horaires,
                            List<LigneJour> lignes) {
    }

    // ── Récapitulatif du mois ────────────────────────────────────────────

    public record Cloture(LocalDateTime le, String par) {
    }

    /** ponctualite : jours à l'heure / jours présents, en %, null sans aucun jour de présence. */
    public record LigneMois(EmployePresence employe, int aLHeure, int enRetard, int absent, int justifie,
                            Integer ponctualite, Integer retardMoyenMin, Suivi suivi) {
    }

    /** cloturable : mois terminé et pas encore clôturé. */
    public record RecapMois(String mois, int joursOuvres, Cloture cloture, boolean cloturable,
                            Integer moyenneFodde, Seuils seuils, List<LigneMois> lignes) {
    }

    // ── Fiche de l'employé ───────────────────────────────────────────────

    /** Case du calendrier : statut null pour un jour non ouvré, à venir ou avant l'embauche. */
    public record JourCalendrier(LocalDate date, boolean ouvre, StatutPresence statut, LocalTime arrivee) {
    }

    /**
     * Justificatif déposé pour un jour : statut EN_ATTENTE, VALIDE ou REFUSE ; document : une pièce est jointe.
     * peutDeposer (sur l'événement) : l'utilisateur peut déposer un nouveau justificatif pour ce jour.
     */
    public record JustificatifJour(UUID id, String statut, String texte, String motifRefus, boolean document) {
    }

    /** Ligne « Retards et absences du mois » ; justifie : Oui / Non. */
    public record Evenement(LocalDate date, LocalTime arrivee, Integer ecartMin, StatutPresence statut,
                            String motif, boolean justifie, JustificatifJour justificatif, boolean peutDeposer) {
    }

    public record FichePresence(EmployePresence employe, String mois, int joursOuvres, int aLHeure,
                                int enRetard, Integer retardMoyenMin, int absent, int justifie,
                                Integer ponctualite, Integer moyenneFodde, Suivi suivi, Seuils seuils,
                                List<JourCalendrier> calendrier, List<Evenement> evenements) {
    }

    // ── Import et correction ─────────────────────────────────────────────

    /** Ligne du fichier telle que lue (texte) : matricule, date, heure d'arrivée, heure de départ. */
    public record LigneFichier(int ligne, String matricule, String date, String arrivee, String depart) {
    }

    public record Fichier(@NotNull List<LigneFichier> lignes) {
    }

    /** existe : le pointage de ce jour existe déjà et sera mis à jour. */
    public record LigneValide(int ligne, UUID employeId, String matricule, String nom, LocalDate date,
                              LocalTime arrivee, LocalTime depart, boolean existe) {
    }

    public record LigneErreur(int ligne, String matricule, String date, String message) {
    }

    public record Apercu(List<LigneValide> valides, List<LigneErreur> erreurs) {
    }

    public record ResultatImport(int crees, int misAJour, int erreurs) {
    }

    public record Correction(@NotNull UUID employeId, @NotNull LocalDate date, LocalTime arrivee,
                             LocalTime depart) {
    }
}
