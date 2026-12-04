package ong.fodde.modules.projets.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import ong.fodde.modules.projets.entity.SousActiviteLigne;

@Repository
public interface SousActiviteLigneRepository extends JpaRepository<SousActiviteLigne, UUID> {

    List<SousActiviteLigne> findByActiviteIdInAndIsDeletedFalseOrderByCreatedAtAsc(Collection<UUID> activiteIds);
}
