package ong.fodde.modules.projets.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import ong.fodde.modules.projets.dto.ProjetRequest.IndicateurSaisi;
import ong.fodde.modules.projets.dto.ProjetRequest.ObjectifSaisi;
import ong.fodde.modules.projets.entity.Programme;
import ong.fodde.modules.projets.entity.StatutProgramme;
import ong.fodde.modules.projets.repository.BailleurRepository;
import ong.fodde.modules.projets.repository.ProgrammeRepository;
import ong.fodde.modules.projets.repository.ProjetRepository;
import ong.fodde.shared.exception.BusinessException;

/** Règles du programme (statut choisi dans « Pilotage ») et du formulaire « Nouveau projet ». */
class ProgrammeProjetTest {

    private final ProgrammeService service = new ProgrammeService(mock(ProgrammeRepository.class),
            mock(ProjetRepository.class), mock(BailleurRepository.class));

    private static Programme programme(StatutProgramme statut, boolean valide) {
        Programme p = new Programme();
        p.setStatut(statut);
        p.setValideRaf(valide);
        p.setValideSe(valide);
        return p;
    }

    @Test
    void unProgrammeNonValideNePassePasEnCours() {
        Programme p = programme(StatutProgramme.BROUILLON, false);
        assertThrows(BusinessException.class, () -> service.changerStatut(p, StatutProgramme.EN_COURS));
    }

    @Test
    void unProgrammeEnCoursSeSuspendPuisReprend() {
        Programme p = programme(StatutProgramme.EN_COURS, true);
        service.changerStatut(p, StatutProgramme.SUSPENDU);
        assertEquals(StatutProgramme.SUSPENDU, p.getStatut());
        service.changerStatut(p, StatutProgramme.EN_COURS);
        assertEquals(StatutProgramme.EN_COURS, p.getStatut());
    }

    @Test
    void unBrouillonNeSeClotureNiNeSeSuspend() {
        Programme p = programme(StatutProgramme.BROUILLON, false);
        assertThrows(BusinessException.class, () -> service.changerStatut(p, StatutProgramme.CLOTURE));
        assertThrows(BusinessException.class, () -> service.changerStatut(p, StatutProgramme.SUSPENDU));
    }

    @Test
    void leMemeStatutNeChangeRien() {
        Programme p = programme(StatutProgramme.BROUILLON, false);
        assertDoesNotThrow(() -> service.changerStatut(p, StatutProgramme.BROUILLON));
        assertDoesNotThrow(() -> service.changerStatut(p, null));
    }

    @Test
    void unObjectifSansIndicateurNeSuffitPas() {
        assertFalse(SaisieProjetService.aUnObjectifAvecIndicateur(null));
        assertFalse(SaisieProjetService.aUnObjectifAvecIndicateur(List.of(new ObjectifSaisi("Objectif", List.of()))));
        assertFalse(SaisieProjetService.aUnObjectifAvecIndicateur(
                List.of(new ObjectifSaisi("Objectif", List.of(new IndicateurSaisi(" ", null, null, null))))));
        assertFalse(SaisieProjetService.aUnObjectifAvecIndicateur(
                List.of(new ObjectifSaisi("", List.of(new IndicateurSaisi("Rendement", "t", null, BigDecimal.TEN))))));
    }

    @Test
    void unObjectifAvecUnIndicateurSuffit() {
        assertTrue(SaisieProjetService.aUnObjectifAvecIndicateur(
                List.of(new ObjectifSaisi("Objectif", List.of(new IndicateurSaisi("Rendement", "t", null, BigDecimal.TEN))))));
    }
}
