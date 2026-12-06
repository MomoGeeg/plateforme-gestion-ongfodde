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
    /** Conventions des projets du programme : id, bailleur, numéro, montant, format de rapport. */
    @Query(value = """
            SELECT f.id, f.bailleur_id, f.reference_convention, f.montant_accorde, f.format_rapport
            FROM financements f
            JOIN projets p ON p.id = f.projet_id
            WHERE p.programme_id = :id AND f.is_deleted = false AND p.is_deleted = false
            ORDER BY f.created_at
            """, nativeQuery = true)
    java.util.List<Object[]> conventionsDesProjets(@Param("id") UUID id);

    @Query("SELECT COUNT(p) FROM Projet p WHERE p.programmeId = :id AND p.isDeleted = false")
    long nombreDeProjets(@Param("id") UUID id);
}
