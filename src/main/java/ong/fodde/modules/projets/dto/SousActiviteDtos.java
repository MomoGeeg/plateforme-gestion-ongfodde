package ong.fodde.modules.projets.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import ong.fodde.modules.projets.entity.StatutValidationActivite;

public final class SousActiviteDtos {

    private SousActiviteDtos() {
    }

    /** Nombres des onglets : À valider, Chez la RAF, Validées, Renvoyées, Toutes. */
    public record Compteurs(long aValider, long chezRaf, long validees, long renvoyees, long toutes) {
    }

    public record LigneSousActivite(
            UUID id,
            String code,
            String titre,
            String activiteTitre,
            UUID responsableId,
            String responsableNom,
            String responsableRole,
            UUID projetId,
            String projetCode,
            String projetTitre,
            String bailleur,
            String lieu,
            LocalDate datePrevuDebut,
            LocalDate datePrevuFin,
            BigDecimal montant,
            LocalDateTime soumiseLe,
            StatutValidationActivite statutValidation) {
    }

    public record ListeSousActivites(Compteurs compteurs, List<LigneSousActivite> lignes) {
    }

    public record LigneBudget(String rubrique, BigDecimal quantite, String unite, BigDecimal prixUnitaire,
                              BigDecimal montant) {
    }

    public record PieceJointe(UUID id, String nom, String typeFichier, Long taille) {
    }

    /** Une étape du circuit. Le commentaire n'est renseigné que pour un renvoi. */
    public record EtapeHistorique(String action, String nom, LocalDateTime date, String commentaire) {
    }

    /** Chiffres de l'activité parente. Les champs non renseignés en base sont à null. */
    public record ActiviteParente(String titre, String cible, Integer cibleValeur, BigDecimal budgetAlloue,
                                  Integer realise, Integer dejaProgramme, Integer cetteSousActivite,
                                  Integer resteAtteindre) {
    }

    public record FicheSousActivite(
            UUID id,
            String code,
            String titre,
            String description,
            StatutValidationActivite statutValidation,
            LocalDateTime soumiseLe,
            String responsableNom,
            String responsableRole,
            UUID projetId,
            String projetCode,
            String projetTitre,
            String imputation,
            String lieu,
            LocalDate datePrevuDebut,
            LocalDate datePrevuFin,
            Integer participantsPrevus,
            String superviseur,
            ActiviteParente activiteParente,
            List<LigneBudget> lignesBudget,
            BigDecimal totalDemande,
            List<PieceJointe> pieces,
            List<EtapeHistorique> historique) {
    }

    public record DecisionRequest(String commentaire) {
    }
}
