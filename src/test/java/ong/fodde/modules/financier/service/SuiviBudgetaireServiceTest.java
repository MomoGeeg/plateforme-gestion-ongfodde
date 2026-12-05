package ong.fodde.modules.financier.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

/** Seuil de l'accord écrit du bailleur : plus de 10 % du budget révisé de la ligne qui reçoit. */
class SuiviBudgetaireServiceTest {

    @Test
    void dixPourCentExactementNeDemandePasDAccord() {
        assertFalse(SuiviBudgetaireService.accordBailleurRequis(new BigDecimal("2500000"), new BigDecimal("25000000")));
    }

    @Test
    void sixPourCentNeDemandePasDAccord() {
        assertFalse(SuiviBudgetaireService.accordBailleurRequis(new BigDecimal("1500000"), new BigDecimal("25000000")));
    }

    @Test
    void auDelaDeDixPourCentDemandeLAccord() {
        assertTrue(SuiviBudgetaireService.accordBailleurRequis(new BigDecimal("2500001"), new BigDecimal("25000000")));
    }

    @Test
    void ligneQuiRecoitSansBudgetDemandeLAccord() {
        assertTrue(SuiviBudgetaireService.accordBailleurRequis(new BigDecimal("1000"), BigDecimal.ZERO));
    }
}
