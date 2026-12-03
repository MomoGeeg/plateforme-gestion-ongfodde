package ong.fodde.modules.projets.repository;

import java.math.BigDecimal;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import ong.fodde.modules.projets.entity.Programme;

@Repository
public interface ProgrammeRepository extends JpaRepository<Programme, UUID> {

    boolean existsByCode(String code);

    /** Somme des budgets des projets rattachés au programme (projets non supprimés). */
    @Query("SELECT COALESCE(SUM(p.budgetTotal), 0) FROM Projet p WHERE p.programmeId = :id AND p.isDeleted = false")
    BigDecimal budgetDesProjets(@Param("id") UUID id);

    /** Dépenses validées des projets du programme imputées au bailleur (via les bailleurs du projet). */
    @Query(value = """
            SELECT COALESCE(SUM(d.montant), 0)
            FROM depenses d
            JOIN projets p ON p.id = d.projet_id
            JOIN projet_bailleurs pb ON pb.projet_id = p.id
            WHERE p.programme_id = :id AND pb.bailleur_id = :bailleurId
              AND d.statut = 'VALIDEE' AND d.is_deleted = false AND p.is_deleted = false
            """, nativeQuery = true)
    BigDecimal depenseValideeDuBailleur(@Param("id") UUID id, @Param("bailleurId") UUID bailleurId);

    /** Nombre de projets rattachés au programme. */
    @Query("SELECT COUNT(p) FROM Projet p WHERE p.programmeId = :id AND p.isDeleted = false")
    long nombreDeProjets(@Param("id") UUID id);
}
