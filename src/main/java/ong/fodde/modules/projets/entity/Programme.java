package ong.fodde.modules.projets.entity;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Programme selon la maquette RP_ProgrammeFiche : regroupe des projets, avec son financement et ses objectifs. */
@Entity
@Table(name = "programmes")
@Getter
@Setter
@NoArgsConstructor
public class Programme {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false, columnDefinition = "uuid")
    private UUID id;

    @Column(name = "code", length = 30, nullable = false, unique = true)
    private String code;

    @Column(name = "titre", length = 300, nullable = false)
    private String titre;

    @Column(name = "description")
    private String description;

    @Column(name = "objectif_general")
    private String objectifGeneral;

    @ElementCollection
    @CollectionTable(name = "programme_domaines", joinColumns = @JoinColumn(name = "programme_id"))
    @Column(name = "domaine", length = 120)
    private List<String> domaines = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "programme_zones", joinColumns = @JoinColumn(name = "programme_id"))
    @Column(name = "zone", length = 200)
    private List<String> zones = new ArrayList<>();

    @OneToMany(mappedBy = "programme", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("ordre ASC")
    private List<ProgrammeObjectif> objectifs = new ArrayList<>();

    @OneToMany(mappedBy = "programme", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ProgrammeFinancement> financements = new ArrayList<>();

    @Column(name = "coordinateur_id", columnDefinition = "uuid")
    private UUID coordinateurId;

    /** Validations requises avant le statut en cours : celle du RAF et celle du Directeur exécutif. */
    @Column(name = "valide_raf", nullable = false)
    private boolean valideRaf = false;

    @Column(name = "valide_se", nullable = false)
    private boolean valideSe = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "statut", length = 30, nullable = false)
    private StatutProgramme statut = StatutProgramme.BROUILLON;

    @Column(name = "date_debut")
    private LocalDate dateDebut;

    @Column(name = "date_fin")
    private LocalDate dateFin;
}
