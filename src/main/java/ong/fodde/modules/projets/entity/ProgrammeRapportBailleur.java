package ong.fodde.modules.projets.entity;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Rapport dû à un bailleur au titre d'un programme : à produire, déposé ou transmis. */
@Entity
@Table(name = "programme_rapports_bailleur")
@Getter
@Setter
@NoArgsConstructor
public class ProgrammeRapportBailleur {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false, columnDefinition = "uuid")
    private UUID id;

    @Column(name = "programme_id", nullable = false)
    private UUID programmeId;

    @Column(name = "bailleur_id")
    private UUID bailleurId;

    @Column(name = "libelle", nullable = false, length = 200)
    private String libelle;

    @Column(name = "echeance", nullable = false)
    private LocalDate echeance;

    @Column(name = "statut", nullable = false, length = 20)
    private String statut;

    /** Type : NARRATIF, NARRATIF_FINANCIER ou FINANCIER. */
    @Column(name = "type_rapport", length = 30)
    private String typeRapport;

    /** Convention de financement concernée (facultative). */
    @Column(name = "convention_id", columnDefinition = "uuid")
    private UUID conventionId;

    @Column(name = "periode_debut")
    private LocalDate periodeDebut;

    @Column(name = "periode_fin")
    private LocalDate periodeFin;

    /** Projets couverts par le rapport. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "rapport_bailleur_projets", joinColumns = @JoinColumn(name = "rapport_id"))
    @Column(name = "projet_id", columnDefinition = "uuid")
    private Set<UUID> projetIds = new HashSet<>();

    @Column(name = "fichier_chemin", columnDefinition = "text")
    private String fichierChemin;

    @Column(name = "fichier_nom", length = 255)
    private String fichierNom;

    @Column(name = "fichier_taille")
    private Long fichierTaille;

    @Column(name = "date_envoi")
    private LocalDate dateEnvoi;

    @Column(name = "commentaire", columnDefinition = "text")
    private String commentaire;
}
