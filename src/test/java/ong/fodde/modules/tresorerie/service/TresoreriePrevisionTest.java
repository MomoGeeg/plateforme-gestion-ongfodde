package ong.fodde.modules.tresorerie.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

/** Découpage de la prévision à 30 jours : semaines et jours de paie. */
class TresoreriePrevisionTest {

    private static final LocalDate LUNDI = LocalDate.of(2026, 12, 7);

    @Test
    void uneDateTombeDansSaSemaine() {
        assertEquals(0, TresorerieService.semaine(LUNDI, LocalDate.of(2026, 12, 13)));
        assertEquals(1, TresorerieService.semaine(LUNDI, LocalDate.of(2026, 12, 16)));
        assertEquals(3, TresorerieService.semaine(LUNDI, LocalDate.of(2027, 1, 3)));
    }

    @Test
    void uneDateDepasseeCompteDansLaPremiereSemaine() {
        assertEquals(0, TresorerieService.semaine(LUNDI, LocalDate.of(2026, 11, 20)));
    }

    @Test
    void uneDateApresLaFenetreEstIgnoree() {
        assertEquals(-1, TresorerieService.semaine(LUNDI, LocalDate.of(2027, 1, 4)));
    }

    @Test
    void joursDePaieDansLaFenetre() {
        assertEquals(List.of(LocalDate.of(2026, 12, 28)),
                TresorerieService.datesPaie(LUNDI, LocalDate.of(2027, 1, 3), 28));
    }

    @Test
    void jourDePaieRameneAuDernierJourDuMois() {
        assertEquals(List.of(LocalDate.of(2027, 2, 28)),
                TresorerieService.datesPaie(LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 28), 31));
    }
}
