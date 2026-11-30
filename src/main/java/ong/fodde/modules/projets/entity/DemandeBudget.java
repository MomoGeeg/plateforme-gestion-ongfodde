package ong.fodde.modules.projets.entity;

import java.math.BigDecimal;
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

/**
 * Modification de la répartition du budget d'un projet validé. Elle ne s'applique qu'après
 * la validation du RAF, puis celle du Directeur exécutif.
 */
@Entity
@Table(name = "demandes_budget")
@Getter
@Setter
@NoArgsConstructor
public class DemandeBudget extends BaseEntity {

    @Column(name = "projet_id", nullable = false, columnDefinition = "uuid")
    private UUID projetId;

    @Column(name = "budget_salaires", precision = 18, scale = 2, nullable = false)
    private BigDecimal budgetSalaires;

    @Column(name = "budget_activites", precision = 18, scale = 2, nullable = false)
    private BigDecimal budgetActivites;

    @Column(name = "budget_achats", precision = 18, scale = 2, nullable = false)
    private BigDecimal budgetAchats;

    @Column(name = "budget_carburant", precision = 18, scale = 2, nullable = false)
    private BigDecimal budgetCarburant;

    @Enumerated(EnumType.STRING)
    @Column(name = "statut", nullable = false, length = 30)
    private StatutDemandeBudget statut;

    @Column(name = "motif_rejet", columnDefinition = "text")
    private String motifRejet;

    @Column(name = "demande_par_id", columnDefinition = "uuid")
    private UUID demandeParId;

    @Column(name = "valide_raf_par_id", columnDefinition = "uuid")
    private UUID valideRafParId;

    @Column(name = "valide_raf_at")
    private LocalDateTime valideRafAt;

    @Column(name = "valide_se_par_id", columnDefinition = "uuid")
    private UUID valideSeParId;

    @Column(name = "valide_se_at")
    private LocalDateTime valideSeAt;
}
