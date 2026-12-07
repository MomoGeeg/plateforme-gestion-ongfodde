package ong.fodde.modules.circuits.entity;

import java.math.BigDecimal;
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
 * Une étape d'un circuit de validation, modifiable en base sans recoder. Deux étapes de même
 * ordre dans la même phase se valident en parallèle. Les lignes « repli » (type TOUS) ne servent
 * que lorsqu'il ne reste aucune étape à une demande (toutes sautées).
 */
@Entity
@Table(name = "circuit_validation")
@Getter
@Setter
@NoArgsConstructor
public class CircuitValidation extends BaseEntity {

    @Enumerated(EnumType.STRING)
    @Column(name = "type_demande", nullable = false, length = 30)
    private TypeCircuit typeDemande;

    @Column(name = "phase", nullable = false, length = 30)
    private String phase = PHASE_DEMANDE;

    @Column(name = "ordre", nullable = false)
    private int ordre;

    @Column(name = "role_valideur", nullable = false, length = 50)
    private String roleValideur;

    @Column(name = "libelle", nullable = false, length = 100)
    private String libelle;

    /** Vide : l'étape vaut pour tout demandeur ; sinon seulement si le demandeur a ce rôle. */
    @Column(name = "role_demandeur", length = 50)
    private String roleDemandeur;

    @Column(name = "repli", nullable = false)
    private boolean repli;

    /** Prévu pour plus tard : le moteur ne l'utilise pas (double validation systématique). */
    @Column(name = "seuil_montant", precision = 15, scale = 2)
    private BigDecimal seuilMontant;

    @Column(name = "actif", nullable = false)
    private boolean actif = true;

    @Column(name = "a_confirmer", nullable = false)
    private boolean aConfirmer = true;

    @Column(name = "modifie_par", columnDefinition = "uuid")
    private UUID modifiePar;

    /** Phase par défaut ; l'achat a aussi la phase BON_COMMANDE. */
    public static final String PHASE_DEMANDE = "DEMANDE";
}
