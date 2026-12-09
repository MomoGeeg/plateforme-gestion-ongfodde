package ong.fodde.modules.financier.entity;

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

/** Justificatif d'une avance : montant, date, pièces ; imputé sur l'avance dès son dépôt (pas de validation). */
@Entity
@Table(name = "justifications_avance")
@Getter
@Setter
@NoArgsConstructor
public class JustificationAvance extends BaseEntity {

    @Column(name = "avance_id", nullable = false, columnDefinition = "uuid")
    private UUID avanceId;

    @Column(name = "montant", nullable = false, precision = 15, scale = 2)
    private BigDecimal montant;

    @Column(name = "date_justification", nullable = false)
    private LocalDate dateJustification;

    @Column(name = "commentaire", columnDefinition = "text")
    private String commentaire;

    @Enumerated(EnumType.STRING)
    @Column(name = "statut", nullable = false, length = 20)
    private StatutJustification statut = StatutJustification.EN_ATTENTE;

    @Column(name = "motif_renvoi", columnDefinition = "text")
    private String motifRenvoi;

    @Column(name = "soumis_par", columnDefinition = "uuid")
    private UUID soumisPar;

    @Column(name = "valide_par", columnDefinition = "uuid")
    private UUID validePar;

    @Column(name = "date_validation")
    private LocalDateTime dateValidation;
}
