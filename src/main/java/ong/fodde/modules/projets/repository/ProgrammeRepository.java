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

    /** Nombre de projets rattachés au programme. */
    @Query("SELECT COUNT(p) FROM Projet p WHERE p.programmeId = :id AND p.isDeleted = false")
    long nombreDeProjets(@Param("id") UUID id);
}
