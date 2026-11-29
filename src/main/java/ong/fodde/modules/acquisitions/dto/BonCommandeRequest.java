package ong.fodde.modules.acquisitions.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** Bon de commande établi par le comptable pour une acquisition approuvée. */
public record BonCommandeRequest(
    @NotBlank String numero,
    @NotBlank String fournisseur,
    @NotNull @DecimalMin("0.01") BigDecimal montant,
    @NotNull LocalDate date
) {}
