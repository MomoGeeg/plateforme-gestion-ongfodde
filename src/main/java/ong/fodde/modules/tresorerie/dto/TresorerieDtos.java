package ong.fodde.modules.tresorerie.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Réponses de la page Trésorerie de la RAF. Jamais de numéro de compte : seulement le nom de la banque. */
public final class TresorerieDtos {

    private TresorerieDtos() {
    }

    /** Page complète : comptes, évolution des soldes, entrées et sorties par mois. */
    public record Tresorerie(int annee, List<CompteTresorerie> comptes, List<SoldeMois> evolution,
            List<FluxMois> flux) {
    }

    /**
     * Un compte, dans l'ordre d'affichage.
     * type : COURANT (banque sans bailleur), PROJET (banque rattachée à un bailleur) ou CAISSE.
     * ecart : solde - solde comptable du dernier relevé (null s'il est nul ou inconnu).
     */
    public record CompteTresorerie(UUID id, String nom, String type, String banque, BigDecimal solde,
            LocalDate dateRapprochement, BigDecimal ecart, BigDecimal plafond) {
    }

    /** Solde de fin de mois (dernier relevé connu à cette date) : total et par compte (même ordre que comptes). */
    public record SoldeMois(int mois, BigDecimal total, List<BigDecimal> comptes) {
    }

    /** Entrées et sorties d'un mois (virements entre comptes exclus). */
    public record FluxMois(int mois, BigDecimal entrees, BigDecimal sorties) {
    }

    /** Une ligne du tableau des mouvements. statut : RAPPROCHE, NON_RAPPROCHE, ECART ou PIECE_MANQUANTE. */
    public record Mouvement(UUID id, LocalDate date, String libelle, String projet, BigDecimal entree,
            BigDecimal sortie, String statut) {
    }

    // ── Plan de trésorerie ──────────────────────────────────────────────────

    /**
     * Plan du jour jusqu'à la fin du 3e mois, par MOIS ou par SEMAINE.
     * tranches : tranches attendues, une à une, pour la simulation côté frontend (aucune écriture en base) ;
     * une tranche est rangée dans la première période dont la fin est postérieure ou égale à sa date
     * (une date dépassée compte dans la première période, une date après la dernière sort du plan).
     * entrees : une ligne par bailleur (montants par période) ; sorties : SALAIRES, APPELS_FONDS,
     * SOUS_ACTIVITES, FONCTIONNEMENT.
     */
    public record PlanTresorerie(LocalDate aujourdhui, String vue, BigDecimal soldeActuel, BigDecimal seuil,
            List<Periode> periodes, List<Tranche> tranches, List<LignePlan> entrees, List<LignePlan> sorties) {
    }

    /** Une colonne du plan : un mois ou une semaine (du lundi au dimanche). */
    public record Periode(LocalDate debut, LocalDate fin) {
    }

    /** Une tranche de convention attendue. */
    public record Tranche(UUID id, String bailleur, BigDecimal montant, LocalDate date) {
    }

    /** Une ligne du tableau : un montant par période (zéro si rien). */
    public record LignePlan(String code, String libelle, List<BigDecimal> montants) {
    }
}
