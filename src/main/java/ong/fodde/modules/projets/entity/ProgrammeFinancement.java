package ong.fodde.modules.projets.entity;

import java.math.BigDecimal;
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

/** Ligne de financement d'un programme. Sans bailleur, c'est une contribution sur fonds propres. */
@Entity
@Table(name = "programme_financements")
@Getter
@Setter
@NoArgsConstructor
public class ProgrammeFinancement {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false, columnDefinition = "uuid")
    private UUID id;

    @ManyToOne
    @JoinColumn(name = "programme_id", nullable = false)
    private Programme programme;

    @Column(name = "bailleur_id", columnDefinition = "uuid")
    private UUID bailleurId;

    @Column(name = "numero_convention", length = 100)
    private String numeroConvention;

    @Column(name = "montant", nullable = false, precision = 18, scale = 2)
    private BigDecimal montant = BigDecimal.ZERO;

    @Column(name = "format_rapport", length = 200)
    private String formatRapport;
}
