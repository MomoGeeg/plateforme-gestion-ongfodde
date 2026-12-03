package ong.fodde.modules.projets.entity;

import java.time.LocalDate;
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
}
