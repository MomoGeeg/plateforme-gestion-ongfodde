package ong.fodde.modules.projets.entity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import ong.fodde.shared.entity.BaseEntity;

@Entity
@Table(name = "activites")
@Getter
@Setter
@NoArgsConstructor
public class Activite extends BaseEntity {

    @Column(name = "projet_id", nullable = false, columnDefinition = "uuid")
    private UUID projetId;

    /** Résultat attendu auquel l'activité contribue (cadre logique). */
    @Column(name = "resultat_id", columnDefinition = "uuid")
    private UUID resultatId;

    @Column(name = "parent_id", columnDefinition = "uuid")
    private UUID parentId;

    @Column(name = "titre", length = 300, nullable = false)
    private String titre;

    @Column(name = "description", columnDefinition = "text")
    private String description;

    @Column(name = "responsable_id", columnDefinition = "uuid")
    private UUID responsableId;

    @Column(name = "date_prevu_debut", nullable = false)
    private LocalDate datePrevuDebut;

    @Column(name = "date_prevu_fin", nullable = false)
    private LocalDate datePrevuFin;

    @Column(name = "date_reel_debut")
    private LocalDate dateReelDebut;

    @Column(name = "date_reel_fin")
    private LocalDate dateReelFin;

    @Column(name = "budget_alloue")
    private BigDecimal budgetAlloue;

    @Column(name = "taux_avancement", nullable = false)
    private Integer tauxAvancement = 0;

    @Enumerated(EnumType.STRING)
    @Column(name = "statut", nullable = false, columnDefinition = "statut_activite")
    private StatutActivite statut = StatutActivite.PLANIFIEE;

    @Enumerated(EnumType.STRING)
    @Column(name = "type_activite", length = 30, nullable = false)
    private TypeActivite type = TypeActivite.ACTIVITE;

    /** Périmètre où l'activité se déroule (même projet). */
    @Column(name = "perimetre_id", columnDefinition = "uuid")
    private UUID perimetreId;

    /** Participants réellement présents (formations surtout), dont femmes. */
    @Column(name = "participants")
    private Integer participants;

    @Column(name = "participants_femmes")
    private Integer participantsFemmes;

    /** Village, quartier, école… où se déroule l'activité. */
    @Column(name = "lieu", length = 200)
    private String lieu;

    /** Résultats, difficultés et recommandations, rédigés après l'activité. */
    @Column(name = "fiche_suivi", columnDefinition = "text")
    private String ficheSuivi;

    /** Planification : public visé (femmes du groupement, élèves, relais…). */
    @Column(name = "cible", length = 300)
    private String cible;

    /** Planification : participants attendus ; les présents viennent de la liste de présence. */
    @Column(name = "participants_prevus")
    private Integer participantsPrevus;

    @Column(name = "objectifs", columnDefinition = "text")
    private String objectifs;

    @Column(name = "indicateurs", columnDefinition = "text")
    private String indicateurs;

    /** Référence d'une sous-activité (SA-NNNN) ; vide pour une activité. */
    @Column(name = "code", length = 12)
    private String code;

    /** Cible chiffrée de l'activité (la colonne cible reste un texte libre). */
    @Column(name = "cible_valeur")
    private Integer cibleValeur;

    /** Circuit de validation d'une sous-activité : RP, puis RAF. */
    @Enumerated(EnumType.STRING)
    @Column(name = "statut_validation", nullable = false, length = 20)
    private StatutValidationActivite statutValidation = StatutValidationActivite.PLANIFIEE;

    @Column(name = "soumise_le")
    private LocalDateTime soumiseLe;

    /** Auteur de la demande (sous-activité) : sert au circuit de validation. */
    @Column(name = "created_by", columnDefinition = "uuid")
    private UUID createdBy;

    @Column(name = "valide_rp_par", columnDefinition = "uuid")
    private UUID valideRpPar;

    @Column(name = "date_valide_rp")
    private LocalDateTime dateValideRp;

    /** RAF qui a validé la sous-activité (colonne validee_par). */
    @Column(name = "validee_par", columnDefinition = "uuid")
    private UUID valideeParRaf;

    @Column(name = "date_validation")
    private LocalDateTime dateValidationRaf;

    /** Motif du dernier renvoi (obligatoire) ; colonne motif_validation. */
    @Column(name = "motif_validation", columnDefinition = "text")
    private String motifValidation;
}
