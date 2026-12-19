package ong.fodde.modules.comptabilite.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Réponses et requêtes de l'espace Comptabilité. Jamais de numéro de compte bancaire : seulement le nom
 * de la banque. Montants en francs CFA.
 */
public final class ComptaDtos {

    private ComptaDtos() {
    }

    // ── Comptes ─────────────────────────────────────────────────────────────

    /**
     * Compte de trésorerie. solde : dernier relevé (comme les pages de la RAF) ; disponible : solde + mouvements
     * enregistrés après ce relevé (contrôle des virements) ; dernierRapprochement : date du dernier relevé
     * rapproché ; ecart : écart du dernier relevé non rapproché (null si aucun).
     */
    public record Compte(UUID id, String nom, String type, String banque, int ordre, BigDecimal solde,
            BigDecimal disponible, BigDecimal plafond, String journal, LocalDate dernierRapprochement,
            BigDecimal ecart) {
    }

    // ── Appels de fonds ─────────────────────────────────────────────────────

    /**
     * Demande validée qui peut entrer dans un appel de fonds. origine : SOUS_ACTIVITE, MISSION, ACHAT ou
     * FACTURE ; imputation : « ChildFund FY27 · Parrainage · 4.13 ».
     */
    public record DemandeIntegrable(String origine, UUID id, String ref, String objet, String demandeur,
            String projet, String imputation, UUID ligneBudgetId, UUID compteId, String compte, BigDecimal montant,
            LocalDate valideeLe, long joursAttente) {
    }

    /** Demande désignée par son origine et son identifiant. */
    public record DemandeRef(String origine, UUID id) {
    }

    public record CreerAppelRequest(List<DemandeRef> demandes) {
    }

    public record ModeRequest(String mode) {
    }

    /** Ligne de la liste des appels de fonds. */
    public record AppelResume(UUID id, String numero, UUID compteId, String compte, LocalDate date, int lignes,
            BigDecimal montant, String statut) {
    }

    /** Une ligne d'un appel de fonds. soldeFaible : moins de 20 % de la ligne budgétaire après l'appel. */
    public record LigneAppel(UUID id, int ordre, String origine, UUID origineId, String ref, String objet,
            String imputation, String beneficiaire, BigDecimal soldeAvant, BigDecimal montant,
            BigDecimal soldeApres, boolean soldeFaible, String mode, boolean payee) {
    }

    /** Étape d'un suivi vertical. etat : FAIT, EN_COURS ou A_VENIR. */
    public record Etape(String libelle, String etat, String nom, LocalDateTime date) {
    }

    /** Pièce rattachée (origine d'une ligne, facture, pro forma) : type et identifiant pour l'ouvrir. */
    public record Piece(String libelle, String type, UUID id) {
    }

    public record AppelFiche(UUID id, String numero, UUID compteId, String compte, String banque, LocalDate date,
            String preparePar, String statut, String motifRenvoi, BigDecimal soldeCompte, BigDecimal montant,
            BigDecimal soldeApres, List<LigneAppel> lignes, String montantEnLettres, List<Etape> circuit,
            List<Piece> pieces, boolean modifiable) {
    }

    // ── Décaissements ───────────────────────────────────────────────────────

    /**
     * Ligne de la page Décaissements. echeance : OK, PROCHE ou RETARD (paiements à justifier).
     */
    public record Decaissement(UUID ligneId, UUID decaissementId, UUID appelId, String appel, int ligneOrdre,
            String beneficiaire, String objet, String projet, String imputation, BigDecimal montant, String mode,
            LocalDate valideLe, LocalDate payeLe, LocalDate dateLimite, LocalDate justifieLe, String echeance,
            UUID compteId) {
    }

    public record DecaissementsPage(long aPayer, long aJustifier, long justifies, List<Decaissement> lignes) {
    }

    // ── Achats ──────────────────────────────────────────────────────────────

    public record Fournisseur(UUID id, String nom, String adresse, String telephone) {
    }

    public record Article(int ordre, String designation, String unite, BigDecimal quantite,
            BigDecimal prixUnitaire, BigDecimal prixTotal) {
    }

    public record ArticleRequest(String designation, String unite, BigDecimal quantite) {
    }

    public record ProformaResume(UUID id, String numero, String objet, String demandeur, String projet,
            String imputation, int recues, int consultees, LocalDate dateLimite, String statut,
            String bonCommande) {
    }

    /** moinsDisant : offre reçue la moins chère. */
    public record Offre(UUID id, UUID fournisseurId, String fournisseur, String adresse, LocalDate recueLe,
            BigDecimal montant, Integer delaiJours, String pieceNom, boolean retenue, boolean moinsDisant) {
    }

    public record ProformaFiche(UUID id, String numero, String objet, UUID projetId, String projet,
            UUID ligneBudgetId, String imputation, String demandeur, LocalDate dateLimite,
            int fournisseursConsultes, String statut, String motifChoix, List<Article> articles,
            List<Offre> offres, UUID bonCommandeId, String bonCommande, String motifRenvoi) {
    }

    public record CreerProformaRequest(String objet, UUID projetId, UUID ligneBudgetId, LocalDate dateLimite,
            UUID acquisitionId, List<ArticleRequest> articles, List<UUID> fournisseurs) {
    }

    public record RetenirRequest(UUID offreId, String motif) {
    }

    public record ConsulterRequest(UUID fournisseurId) {
    }

    public record PrixRequest(int ordre, BigDecimal prixUnitaire) {
    }

    public record CreerBonRequest(String referenceBailleur, LocalDate dateLivraison, String lieuLivraison,
            String modalitesPaiement, UUID compteId, List<PrixRequest> prix) {
    }

    public record FactureRequest(String numero, LocalDate date) {
    }

    /** enRetard : livraison prévue dépassée et bon pas encore livré. */
    public record BonResume(UUID id, String numero, String fournisseur, String projet, String imputation,
            BigDecimal montant, LocalDate livraisonPrevue, boolean enRetard, String statut) {
    }

    public record BonFiche(UUID id, String numero, UUID projetId, String projet, String imputation,
            UUID fournisseurId, String fournisseur, String fournisseurAdresse, UUID proformaId, String proforma,
            String referenceBailleur, LocalDate dateEmission, String signePar, LocalDate livraisonPrevue,
            String lieuLivraison, LocalDate livreLe, String modalitesPaiement, String statut,
            List<Article> articles, BigDecimal total, String totalEnLettres, List<Etape> suivi,
            String factureNumero, LocalDate factureDate, boolean bonLivraison, boolean bonSigne,
            UUID compteId, String compte, boolean facture, String fournisseurTelephone, String fournisseurRc,
            String fournisseurNinea) {
    }

    // ── Mouvements et virements ─────────────────────────────────────────────

    /** origine : APPEL_FONDS, VIREMENT, TRANCHE, CHARGES_SOCIALES, FRAIS_BANCAIRES ou AUTRE. */
    public record MouvementLigne(UUID id, LocalDate date, UUID compteId, String compte, String libelle,
            String origine, String origineRef, BigDecimal entree, BigDecimal sortie, String rapprochement) {
    }

    public record MouvementsPage(long total, int page, int taille, List<MouvementLigne> lignes) {
    }

    /** sens : ENTREE ou SORTIE ; origine : TRANCHE, CHARGES_SOCIALES, FRAIS_BANCAIRES ou AUTRE (défaut). */
    public record MouvementRequest(UUID compteId, LocalDate date, String libelle, String sens, BigDecimal montant,
            String origine, UUID projetId, String reference, String motif) {
    }

    public record VirementRequest(UUID debitId, UUID creditId, BigDecimal montant, LocalDate date, String motif,
            String reference) {
    }

    // ── Rapprochement ───────────────────────────────────────────────────────

    public record MouvementPointable(UUID id, LocalDate date, String libelle, String origine, BigDecimal entree,
            BigDecimal sortie, boolean pointe) {
    }

    public record OperationReleve(UUID id, String libelle, LocalDate date, BigDecimal montant, String sens,
            boolean enregistree) {
    }

    /**
     * Rapprochement d'un compte pour un mois. soldeReleve : saisi ; soldeComptable : solde comptable du
     * relevé précédent + mouvements du mois ; peutValider : écart nul et tous les mouvements pointés.
     */
    public record Rapprochement(UUID compteId, String mois, LocalDate fin, UUID releveId, BigDecimal soldeReleve,
            BigDecimal soldeComptable, BigDecimal ecart, List<MouvementPointable> mouvements, int pointes,
            List<OperationReleve> surReleve, LocalDate dernierValide, boolean valide, boolean peutValider) {
    }

    public record SoldeReleveRequest(UUID compteId, String mois, BigDecimal solde) {
    }

    public record PointerRequest(UUID compteId, String mois, UUID mouvementId, boolean pointe) {
    }

    public record RapprochementRequest(UUID compteId, String mois) {
    }

    /** Opération lue sur le relevé (sens ENTREE ou SORTIE). */
    public record OperationReleveRequest(UUID compteId, String mois, String libelle, LocalDate date, BigDecimal montant,
            String sens) {
    }

    /** Enregistrement sur la plateforme d'une opération du relevé ; origine : défaut FRAIS_BANCAIRES pour une sortie. */
    public record EnregistrerOperationRequest(String origine) {
    }

    // ── Export Sage ─────────────────────────────────────────────────────────

    /** etat : PRETE, COMPTE_MANQUANT ou EXPORTEE. */
    public record OperationSage(UUID id, LocalDate date, String journal, String piece, String libelle,
            String compteSage, String analytique, BigDecimal debit, BigDecimal credit, boolean justificatif,
            String etat, LocalDate exporteeLe) {
    }

    /** sorties, entrees, virements : répartition des opérations du mois ; montantPret : total des opérations prêtes. */
    public record ExportSage(String mois, long operations, long pretes, long sansJustificatif, long sansCompte,
            List<OperationSage> lignes, long sorties, long entrees, long virements, BigDecimal montantPret) {
    }

    /** Correspondances Sage : lignes budgétaires, journaux des comptes, codes analytiques, tranches et virements. */
    public record LigneSage(UUID id, String projet, String imputation, String intitule, String compteSage) {
    }

    public record CodeSage(UUID id, String nom, String code) {
    }

    public record ParametresSage(String compteTranches, String compteVirements, String compteChargesSociales,
            String compteFraisBancaires, String compteAutres, List<CodeSage> journaux,
            List<CodeSage> projets, List<LigneSage> lignes) {
    }

    /** type : LIGNE, JOURNAL, PROJET (avec id), TRANCHES, VIREMENTS, CHARGES_SOCIALES, FRAIS_BANCAIRES ou AUTRES. */
    public record ParametreSageRequest(String type, UUID id, String valeur) {
    }

    // ── Projets et lignes budgétaires (formulaires) ─────────────────────────

    public record LigneBudget(UUID id, String libelle) {
    }

    public record ProjetBudget(UUID id, String nom, List<LigneBudget> lignes) {
    }

    // ── Tableau de bord ─────────────────────────────────────────────────────

    public record Alerte(String type, String titre, String detail) {
    }

    public record ProjetDecaisse(String projet, String bailleur, BigDecimal montant) {
    }

    /**
     * Tableau de bord du comptable. appelsAPreparer : demandes validées pas encore dans un appel ;
     * bonsEnCours : émis ou livrés ; nonRapproches : mouvements non rapprochés.
     */
    public record TableauBord(long appelsAPreparer, long appelsAnciens, long decaissementsAPayer,
            BigDecimal montantAPayer, long bonsEnCours, long livraisonsEnRetard, long nonRapproches,
            LocalDate dernierRapprochement, List<DemandeIntegrable> aPreparer, List<Decaissement> aPayer,
            List<Alerte> alertes, String moisDecaissements, List<ProjetDecaisse> decaissementsParProjet,
            List<Compte> comptes) {
    }

    /** Mois « AAAA-MM ». */
    public record MoisRequest(String mois) {
    }

    /** Pastilles du menu. */
    public record Compteurs(long appelsAPreparer, long decaissementsAPayer) {
    }
}
