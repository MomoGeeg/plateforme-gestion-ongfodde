package ong.fodde.modules.projets.entity;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Objectif spécifique d'un programme (OS1, OS2, …), dans l'ordre de la fiche. */
@Entity
@Table(name = "programme_objectifs")
@Getter
@Setter
@NoArgsConstructor
public class ProgrammeObjectif {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false, columnDefinition = "uuid")
    private UUID id;

    @ManyToOne
    @JoinColumn(name = "programme_id", nullable = false)
    private Programme programme;

    @Column(name = "ordre", nullable = false)
    private Integer ordre;

    @Column(name = "libelle", nullable = false)
    private String libelle;
}
