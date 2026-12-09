package ong.fodde.modules.projets.entity;

import java.time.LocalDate;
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

    /** Poste occupé sur le projet (RP, Chargé de projet, Animateur…). */
    @Column(name = "poste_sur_projet", nullable = false, length = 60)
    private String posteSurProjet;

    @Column(name = "date_debut", nullable = false)
    private LocalDate dateDebut;

    /** Vide : jusqu'à la fin du projet. */
    @Column(name = "date_fin")
    private LocalDate dateFin;
}
