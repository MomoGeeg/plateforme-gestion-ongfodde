package ong.fodde.modules.projets.entity;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import ong.fodde.shared.entity.BaseEntity;

/** Une rubrique du budget d'une sous-activité (quantité × prix unitaire). */
@Entity
@Table(name = "sous_activite_lignes")
@Getter
@Setter
@NoArgsConstructor
public class SousActiviteLigne extends BaseEntity {

    @Column(name = "activite_id", nullable = false, columnDefinition = "uuid")
    private UUID activiteId;

    @Column(name = "rubrique", length = 200, nullable = false)
    private String rubrique;

    @Column(name = "quantite", nullable = false)
    private BigDecimal quantite;

    @Column(name = "unite", length = 40)
    private String unite;

    @Column(name = "prix_unitaire", nullable = false)
    private BigDecimal prixUnitaire;

    @Column(name = "montant", nullable = false)
    private BigDecimal montant;
}
