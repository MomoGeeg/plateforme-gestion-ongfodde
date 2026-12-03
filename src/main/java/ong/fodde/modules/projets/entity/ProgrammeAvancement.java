package ong.fodde.modules.projets.entity;

import java.math.BigDecimal;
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

/** Avancement mensuel d'un programme : réalisé et attendu, en pourcentage. */
@Entity
@Table(name = "programme_avancement_mensuel")
@Getter
@Setter
@NoArgsConstructor
public class ProgrammeAvancement {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false, columnDefinition = "uuid")
    private UUID id;

    @Column(name = "programme_id", nullable = false)
    private UUID programmeId;

    @Column(name = "mois", nullable = false)
    private LocalDate mois;

    @Column(name = "avancement_reel", nullable = false, precision = 6, scale = 2)
    private BigDecimal avancementReel;

    @Column(name = "avancement_attendu", nullable = false, precision = 6, scale = 2)
    private BigDecimal avancementAttendu;
}
