package ong.fodde.modules.projets.dto;

import java.math.BigDecimal;

/**
 * Répartition du budget d'un projet en rubriques. Leur somme ne dépasse pas 90 % du budget :
 * les 10 % restants sont gardés pour les imprévus.
 */
public record RepartitionBudget(
    BigDecimal salaires,
    BigDecimal activites,
    BigDecimal achats,
    BigDecimal carburant
) {
    /** Somme des rubriques (une rubrique vide compte pour zéro). */
    public BigDecimal total() {
        BigDecimal t = BigDecimal.ZERO;
        for (BigDecimal m : new BigDecimal[] {salaires, activites, achats, carburant}) {
            if (m != null) {
                t = t.add(m);
            }
        }
        return t;
    }
}
