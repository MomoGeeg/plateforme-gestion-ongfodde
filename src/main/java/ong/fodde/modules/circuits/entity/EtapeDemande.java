package ong.fodde.modules.circuits.entity;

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
 * Étape de validation d'une demande précise, copiée du circuit au moment de la soumission :
 * modifier un circuit ne change pas les demandes déjà en route.
 */
@Entity
@Table(name = "etape_demande")
@Getter
@Setter
@NoArgsConstructor
public class EtapeDemande extends BaseEntity {

    @Enumerated(EnumType.STRING)
    @Column(name = "type_demande", nullable = false, length = 30)
    private TypeCircuit typeDemande;

    @Column(name = "demande_id", nullable = false, columnDefinition = "uuid")
    private UUID demandeId;

    @Column(name = "demandeur_id", columnDefinition = "uuid")
    private UUID demandeurId;

    @Column(name = "phase", nullable = false, length = 30)
    private String phase;

    @Column(name = "ordre", nullable = false)
    private int ordre;

    @Column(name = "role_valideur", nullable = false, length = 50)
    private String roleValideur;

    @Column(name = "libelle", nullable = false, length = 100)
    private String libelle;

    @Enumerated(EnumType.STRING)
    @Column(name = "statut", nullable = false, length = 20)
    private StatutEtape statut = StatutEtape.EN_ATTENTE;

    @Column(name = "motif", length = 500)
    private String motif;

    @Column(name = "decide_par", columnDefinition = "uuid")
    private UUID decidePar;

    @Column(name = "decide_le")
    private LocalDateTime decideLe;
}
