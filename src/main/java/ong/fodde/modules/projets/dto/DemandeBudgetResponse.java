package ong.fodde.modules.projets.dto;

import java.time.LocalDateTime;
import java.util.UUID;

import ong.fodde.modules.projets.entity.StatutDemandeBudget;

public record DemandeBudgetResponse(
    UUID id,
    UUID projetId,
    RepartitionBudget repartition,
    StatutDemandeBudget statut,
    String motifRejet,
    UUID demandeParId,
    UUID valideRafParId,
    LocalDateTime valideRafAt,
    UUID valideSeParId,
    LocalDateTime valideSeAt,
    LocalDateTime createdAt
) {}
