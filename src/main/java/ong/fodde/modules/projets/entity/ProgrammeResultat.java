package ong.fodde.modules.projets.entity;

import java.math.BigDecimal;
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

/** Résultat mesuré d'un programme, rattaché à un objectif spécifique (OS1, OS2, …). */
@Entity
@Table(name = "programme_resultats")
@Getter
@Setter
@NoArgsConstructor
public class ProgrammeResultat {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false, columnDefinition = "uuid")
    private UUID id;

    @Column(name = "programme_id", nullable = false)
    private UUID programmeId;

    @Column(name = "objectif_ordre", nullable = false)
    private Integer objectifOrdre;

    @Column(name = "libelle", nullable = false, length = 300)
    private String libelle;

    @Column(name = "unite", length = 50)
    private String unite;

    @Column(name = "cible", nullable = false, precision = 18, scale = 2)
    private BigDecimal cible;

    @Column(name = "atteint", nullable = false, precision = 18, scale = 2)
    private BigDecimal atteint;

    @Column(name = "verifie_se", nullable = false)
    private boolean verifieSe;
}
