package ong.fodde.modules.accueil.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Tableau de bord de la RAF. Une valeur null signifie « aucune donnée » (affichée « — »),
 * distincte de zéro.
 */
public final class TableauDeBordRafDtos {

    private TableauDeBordRafDtos() {
    }

    public record TableauDeBordRaf(
            int annee,
            Tresorerie tresorerie,
            List<BigDecimal> depensesReelles,
            List<BigDecimal> depensesPrevues,
            ContratsEnFin contrats,
            Avances avances,
            List<Alerte> alertes,
            List<FondsBailleur> fondsParBailleur,
            Effectif effectif) {
    }

    /**
     * Trésorerie (comptes_tresorerie, releves_tresorerie) : jamais de numéro de compte, seulement son nom court.
     * disponible = somme des derniers relevés des comptes actifs ; solde d'un compte = son dernier relevé.
     */
    public record Tresorerie(BigDecimal disponible, Integer nombreComptes, List<Compte> comptes,
                             LocalDate dernierRapprochement) {
    }

    public record Compte(String nom, BigDecimal solde) {
    }

    public record ContratsEnFin(int nombre, List<String> noms, LocalDate jusquAu) {
    }

    public record Avances(BigDecimal nonJustifie, BigDecimal plusDe30Jours) {
    }

    /** type : TRANCHE, RAPPORT, BUDGET, AVANCE, CONTRAT ; urgence : jours restants (négatif = en retard). */
    public record Alerte(String type, String texte, String detail, int urgence) {
    }

    public record FondsBailleur(String bailleur, BigDecimal montant) {
    }

    public record Effectif(Integer enPoste, Integer enConge) {
    }
}
