package ong.fodde.modules.tresorerie.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Réponses de la page Trésorerie de la RAF. Jamais de numéro de compte : seulement le nom de la banque. */
public final class TresorerieDtos {

    private TresorerieDtos() {
    }

    /** Page complète : comptes, évolution des soldes, entrées et sorties par mois, prévision à 30 jours. */
    public record Tresorerie(int annee, List<CompteTresorerie> comptes, List<SoldeMois> evolution,
            List<FluxMois> flux, Prevision prevision) {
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

    /** Prévision : solde actuel, seuil d'alerte et quatre semaines à partir du lundi de la semaine en cours. */
    public record Prevision(BigDecimal soldeActuel, BigDecimal seuil, List<Semaine> semaines) {
    }

    /** Une semaine de prévision ; solde = solde projeté en fin de semaine. */
    public record Semaine(LocalDate debut, LocalDate fin, BigDecimal entrees, BigDecimal sorties, BigDecimal solde) {
    }

    /** Une ligne du tableau des mouvements. statut : RAPPROCHE, NON_RAPPROCHE, ECART ou PIECE_MANQUANTE. */
    public record Mouvement(UUID id, LocalDate date, String libelle, String projet, BigDecimal entree,
            BigDecimal sortie, String statut) {
    }
}
