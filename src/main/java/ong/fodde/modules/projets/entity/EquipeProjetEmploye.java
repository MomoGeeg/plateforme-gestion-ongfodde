package ong.fodde.modules.projets.entity;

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

/** Employé affecté à l'équipe d'un projet par la RH. */
@Entity
@Table(name = "equipe_projet_employes")
@Getter
@Setter
@NoArgsConstructor
public class EquipeProjetEmploye extends BaseEntity {

    @Column(name = "projet_id", nullable = false, columnDefinition = "uuid")
    private UUID projetId;

    @Column(name = "employe_id", nullable = false, columnDefinition = "uuid")
    private UUID employeId;

    @Enumerated(EnumType.STRING)
    @Column(name = "fonction", nullable = false, length = 30)
    private FonctionEquipe fonction = FonctionEquipe.MEMBRE;
}
