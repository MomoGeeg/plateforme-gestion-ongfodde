package ong.fodde.modules.circuits.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import ong.fodde.modules.circuits.entity.CircuitValidation;

public interface CircuitValidationRepository extends JpaRepository<CircuitValidation, UUID> {

    List<CircuitValidation> findByActifTrueAndIsDeletedFalse();
}
