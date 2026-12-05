package ong.fodde.modules.projets.entity;

import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Pièce jointe d'un rapport aux bailleurs (annexe). */
@Entity
@Table(name = "rapport_bailleur_annexes")
@Getter
@Setter
@NoArgsConstructor
public class RapportBailleurAnnexe {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false, columnDefinition = "uuid")
    private UUID id;

    @Column(name = "rapport_id", nullable = false, columnDefinition = "uuid")
    private UUID rapportId;

    @Column(name = "nom", nullable = false, length = 255)
    private String nom;

    @Column(name = "chemin", nullable = false, columnDefinition = "text")
    private String chemin;

    @Column(name = "taille")
    private Long taille;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
