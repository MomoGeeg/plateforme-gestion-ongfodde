package ong.fodde.modules.financier.entity;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import ong.fodde.shared.entity.BaseEntity;

/** Pièce jointe d'un justificatif d'avance (fichier dans le stockage). */
@Entity
@Table(name = "pieces_justification")
@Getter
@Setter
@NoArgsConstructor
public class PieceJustification extends BaseEntity {

    @Column(name = "justification_id", nullable = false, columnDefinition = "uuid")
    private UUID justificationId;

    @Column(name = "nom", nullable = false)
    private String nom;

    @Column(name = "chemin", nullable = false, columnDefinition = "text")
    private String chemin;

    @Column(name = "type_fichier", length = 20)
    private String typeFichier;

    @Column(name = "taille")
    private Long taille;

    @Column(name = "ajoute_par", columnDefinition = "uuid")
    private UUID ajoutePar;
}
