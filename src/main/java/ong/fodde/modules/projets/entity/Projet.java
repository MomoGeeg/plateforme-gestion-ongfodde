package ong.fodde.modules.projets.entity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import ong.fodde.modules.auth.entity.User;
import ong.fodde.shared.entity.BaseEntity;

@Entity
@Table(name = "projets")
@Getter
@Setter
@NoArgsConstructor
public class Projet extends BaseEntity {

    @Column(name = "code", length = 30, nullable = false, unique = true)
    private String code;

    @Column(name = "titre", length = 300, nullable = false)
    private String titre;

    @Column(name = "description", columnDefinition = "text")
    private String description;

    @Column(name = "objectif_general", columnDefinition = "text")
    private String objectifGeneral;

    @Column(name = "zone_geographique", length = 200)
    private String zoneGeographique;

    /** Intermédiaire du bailleur (une autre ONG), facultatif. */
    @Column(name = "bailleur_intermediaire", length = 200)
    private String bailleurIntermediaire;

    /** Axe programmatique du PTA. */
    @Column(name = "axe_programmatique", length = 200)
    private String axeProgrammatique;

    @Column(name = "date_debut", nullable = false)
    private LocalDate dateDebut;

    @Column(name = "date_fin", nullable = false)
    private LocalDate dateFin;

    @Column(name = "budget_total", nullable = false)
    private BigDecimal budgetTotal;

    /** Répartition du budget en rubriques (au plus 90 % du budget, le reste pour les imprévus). */
    @Column(name = "budget_salaires", precision = 18, scale = 2)
    private BigDecimal budgetSalaires;

    @Column(name = "budget_activites", precision = 18, scale = 2)
    private BigDecimal budgetActivites;

    @Column(name = "budget_achats", precision = 18, scale = 2)
    private BigDecimal budgetAchats;

    @Column(name = "budget_carburant", precision = 18, scale = 2)
    private BigDecimal budgetCarburant;

    @Enumerated(EnumType.STRING)
    @Column(name = "devise", nullable = false, columnDefinition = "devise")
    private Devise devise = Devise.XOF;

    @Enumerated(EnumType.STRING)
    @Column(name = "statut", nullable = false, columnDefinition = "statut_projet")
    private StatutProjet statut = StatutProjet.BROUILLON;

    @Column(name = "responsable_id", nullable = false, columnDefinition = "uuid")
    private UUID responsableId;

    /** Chef de projet (en général un chargé de programme) : complète le cadre logique. */
    @Column(name = "chef_projet_id", columnDefinition = "uuid")
    private UUID chefProjetId;

    /** Dernier motif de renvoi en brouillon (RAF ou SE). */
    @Column(name = "motif_renvoi", columnDefinition = "text")
    private String motifRenvoi;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
        name = "projet_bailleurs",
        joinColumns = @JoinColumn(name = "projet_id", columnDefinition = "uuid"),
        inverseJoinColumns = @JoinColumn(name = "bailleur_id", columnDefinition = "uuid")
    )
    private Set<Bailleur> bailleurs = new HashSet<>();

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
        name = "equipe_projet",
        joinColumns = @JoinColumn(name = "projet_id", columnDefinition = "uuid"),
        inverseJoinColumns = @JoinColumn(name = "user_id", columnDefinition = "uuid")
    )
    private Set<User> equipe = new HashSet<>();

    /** Programme auquel le projet est rattaché (facultatif tant que le projet n'est pas soumis). */
    @Column(name = "programme_id", columnDefinition = "uuid")
    private UUID programmeId;
}
