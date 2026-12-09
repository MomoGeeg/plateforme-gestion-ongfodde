package ong.fodde.modules.tresorerie.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import ong.fodde.modules.tresorerie.dto.TresorerieDtos.Periode;

/** Découpage du plan de trésorerie : périodes, rangement des dates, fonctionnement et jours de paie. */
class PlanTresorerieTest {

    private static final LocalDate AUJOURDHUI = LocalDate.of(2026, 12, 9);

    @Test
    void troisMoisAPartirDuJour() {
        List<Periode> p = PlanTresorerieService.periodes(AUJOURDHUI, PlanTresorerieService.MOIS);
        assertEquals(List.of(
                new Periode(AUJOURDHUI, LocalDate.of(2026, 12, 31)),
                new Periode(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31)),
                new Periode(LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 28))), p);
    }

    @Test
    void douzeSemainesDuLundiAuDimanche() {
        List<Periode> p = PlanTresorerieService.periodes(AUJOURDHUI, PlanTresorerieService.SEMAINE);
        assertEquals(12, p.size());
        assertEquals(LocalDate.of(2026, 12, 7), p.get(0).debut());
        assertEquals(LocalDate.of(2027, 2, 28), p.get(11).fin());
    }

    @Test
    void uneDateDepasseeVaDansLaPremierePeriodeEtUneDateTropLointeSort() {
        List<Periode> p = PlanTresorerieService.periodes(AUJOURDHUI, PlanTresorerieService.MOIS);
        assertEquals(0, PlanTresorerieService.index(p, LocalDate.of(2026, 11, 20)));
        assertEquals(0, PlanTresorerieService.index(p, LocalDate.of(2026, 12, 15)));
        assertEquals(1, PlanTresorerieService.index(p, LocalDate.of(2027, 1, 10)));
        assertEquals(2, PlanTresorerieService.index(p, LocalDate.of(2027, 2, 20)));
        assertEquals(-1, PlanTresorerieService.index(p, LocalDate.of(2027, 3, 15)));
    }

    @Test
    void leFonctionnementDuMoisVaEnEntierDansSonMois() {
        List<Periode> p = PlanTresorerieService.periodes(AUJOURDHUI, PlanTresorerieService.MOIS);
        BigDecimal[] t = PlanTresorerieService.repartir(p, YearMonth.of(2026, 12), new BigDecimal("2500000"));
        assertEquals(List.of(2500000L, 0L, 0L), Arrays.stream(t).map(BigDecimal::longValueExact).toList());
    }

    @Test
    void leFonctionnementParSemaineGardeLeTotalDuMois() {
        List<Periode> p = PlanTresorerieService.periodes(AUJOURDHUI, PlanTresorerieService.SEMAINE);
        BigDecimal[] t = PlanTresorerieService.repartir(p, YearMonth.of(2027, 1), new BigDecimal("3000000"));
        assertEquals(0, new BigDecimal("3000000").compareTo(Arrays.stream(t).reduce(BigDecimal.ZERO, BigDecimal::add)));
        // Semaine du 28/12 : 3 jours de janvier sur 31.
        assertEquals(0, new BigDecimal("290323").compareTo(t[3]));
    }

    @Test
    void joursDePaieAPartirDuJour() {
        assertEquals(List.of(LocalDate.of(2026, 12, 28), LocalDate.of(2027, 1, 28), LocalDate.of(2027, 2, 28)),
                PlanTresorerieService.datesPaie(AUJOURDHUI, LocalDate.of(2027, 2, 28), 28));
        assertEquals(List.of(LocalDate.of(2027, 2, 28)),
                PlanTresorerieService.datesPaie(LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 28), 31));
    }
}
