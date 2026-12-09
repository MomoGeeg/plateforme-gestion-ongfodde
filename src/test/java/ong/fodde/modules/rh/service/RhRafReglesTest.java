package ong.fodde.modules.rh.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.Set;

import org.junit.jupiter.api.Test;

import ong.fodde.shared.exception.BusinessException;

/** Règles des pages RH de la RAF : affectations, évaluations en retard, jours ouvrés. */
class RhRafReglesTest {

    private static final LocalDate DEBUT_PROJET = LocalDate.of(2025, 1, 1);
    private static final LocalDate FIN_PROJET = LocalDate.of(2027, 12, 31);

    @Test
    void lesDatesDAffectationRestentDansLeProjet() {
        RhEquipesService.controlerDates(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 6, 30), DEBUT_PROJET, FIN_PROJET);
        RhEquipesService.controlerDates(LocalDate.of(2027, 1, 1), null, DEBUT_PROJET, FIN_PROJET);
        assertThrows(BusinessException.class, () ->
                RhEquipesService.controlerDates(LocalDate.of(2027, 6, 30), LocalDate.of(2027, 1, 1), DEBUT_PROJET, FIN_PROJET));
        assertThrows(BusinessException.class, () ->
                RhEquipesService.controlerDates(LocalDate.of(2024, 12, 1), LocalDate.of(2025, 6, 30), DEBUT_PROJET, FIN_PROJET));
        assertThrows(BusinessException.class, () ->
                RhEquipesService.controlerDates(LocalDate.of(2027, 1, 1), LocalDate.of(2028, 1, 31), DEBUT_PROJET, FIN_PROJET));
    }

    @Test
    void chevauchementDesPeriodes() {
        LocalDate j1 = LocalDate.of(2025, 1, 1);
        LocalDate j2 = LocalDate.of(2025, 6, 30);
        LocalDate j3 = LocalDate.of(2025, 7, 1);
        LocalDate j4 = LocalDate.of(2025, 12, 31);
        assertFalse(RhEquipesService.chevauchent(j1, j2, j3, j4));
        assertTrue(RhEquipesService.chevauchent(j1, j3, j3, j4), "un jour commun");
        assertTrue(RhEquipesService.chevauchent(j1, null, j3, j4), "sans fin : jusqu'au bout du projet");
        assertFalse(RhEquipesService.chevauchent(j3, null, j1, j2));
    }

    @Test
    void enRetardEstCalcule() {
        LocalDate aujourdhui = LocalDate.of(2026, 12, 9);
        assertEquals("EN_RETARD", RhEvaluationsService.statut("PLANIFIEE", LocalDate.of(2026, 12, 8), aujourdhui));
        assertEquals("PLANIFIEE", RhEvaluationsService.statut("PLANIFIEE", aujourdhui, aujourdhui));
        assertEquals("REALISEE", RhEvaluationsService.statut("REALISEE", LocalDate.of(2026, 11, 1), aujourdhui));
        assertEquals("A_PLANIFIER", RhEvaluationsService.statut("A_PLANIFIER", null, aujourdhui));
    }

    @Test
    void joursOuvres() {
        assertEquals(5, CalendrierConges.compter(LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 13), Set.of()));
        assertEquals(8, CalendrierConges.compter(LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 31),
                Set.of(LocalDate.of(2026, 12, 25))));
    }

    @Test
    void ordreDesServices() {
        assertTrue(RhEmployesService.rangService("Secrétariat exécutif") < RhEmployesService.rangService("Programmes"));
        assertEquals(RhEmployesService.rangService(null), RhEmployesService.rangService("Service inconnu"));
    }
}
