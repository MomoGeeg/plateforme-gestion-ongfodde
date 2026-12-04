package ong.fodde.modules.projets.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import ong.fodde.modules.projets.entity.Activite;
import ong.fodde.modules.projets.entity.StatutActivite;

@Repository
public interface ActiviteRepository extends JpaRepository<Activite, UUID> {

    List<Activite> findByProjetId(UUID projetId);

    List<Activite> findByStatut(StatutActivite statut);

    long countByPerimetreIdAndIsDeletedFalse(UUID perimetreId);

    List<Activite> findByResponsableIdAndIsDeletedFalse(UUID responsableId);

    List<Activite> findByPerimetreIdInAndIsDeletedFalse(java.util.Collection<UUID> perimetreIds);

    /** Sous-activités (rattachées à une activité parente), toutes non supprimées. */
    List<Activite> findByParentIdIsNotNullAndIsDeletedFalse();

    /** Sous-activités d'une même activité parente. */
    List<Activite> findByParentIdAndIsDeletedFalse(UUID parentId);

    /** Prochain numéro de référence SA-NNNN (séquence seq_sous_activite). */
    @Query(value = "select nextval('seq_sous_activite')", nativeQuery = true)
    Long prochainNumeroSousActivite();
}
