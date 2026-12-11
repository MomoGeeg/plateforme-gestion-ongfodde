package ong.fodde.modules.rh.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import ong.fodde.modules.rh.dto.PresenceDtos.Horaires;
import ong.fodde.modules.rh.dto.PresenceDtos.JustificatifJour;
import ong.fodde.modules.rh.dto.PresenceDtos.Seuils;
import ong.fodde.modules.rh.dto.PresenceDtos.StatutPresence;
import ong.fodde.modules.rh.dto.PresenceDtos.Suivi;
import ong.fodde.modules.rh.service.PresenceCalcul.Journee;
import ong.fodde.modules.rh.service.PresenceCalcul.Justification;
import ong.fodde.modules.rh.service.PresenceCalcul.Pointage;
import ong.fodde.modules.rh.service.ReleveHoraireService.LigneJour;
import ong.fodde.modules.rh.service.ReleveHoraireService.Releve;

/** Règles des présences : statut du jour, ponctualité, suivi, relevés horaires, lecture du fichier. */
class PresencesReglesTest {

    private static final Horaires H = new Horaires(LocalTime.of(8, 0), 15, LocalTime.of(17, 15));
    private static final Seuils S = new Seuils(4, 2);
    private static final LocalDate J = LocalDate.of(2026, 12, 10);

    @Test
    void uneJustificationPasseAvantLePointage() {
        Journee j = PresenceCalcul.journee(J, new Justification(J, J, "Mission · OM-2026-041"),
                new Pointage(LocalTime.of(9, 0), null), H);
        assertEquals(StatutPresence.JUSTIFIE, j.statut());
        assertEquals("Mission · OM-2026-041", j.motif());
    }

    @Test
    void sansPointageNiJustificationCestUneAbsence() {
        Journee j = PresenceCalcul.journee(J, null, null, H);
        assertEquals(StatutPresence.ABSENT, j.statut());
        assertEquals("Aucun pointage", j.motif());
    }

    @Test
    void leRetardCommenceApresLaTolerance() {
        assertEquals(StatutPresence.A_L_HEURE,
                PresenceCalcul.journee(J, null, new Pointage(LocalTime.of(8, 15), null), H).statut());
        Journee retard = PresenceCalcul.journee(J, null, new Pointage(LocalTime.of(8, 31), null), H);
        assertEquals(StatutPresence.EN_RETARD, retard.statut());
        // L'écart se compte depuis l'heure d'entrée (maquette : 08:31 → +31 min).
        assertEquals(31, retard.ecartMin());
    }

    @Test
    void ponctualiteSurLesJoursPresents() {
        assertEquals(74, PresenceCalcul.ponctualite(14, 5));
        assertNull(PresenceCalcul.ponctualite(0, 0));
    }

    @Test
    void suiviSelonLesSeuils() {
        assertEquals(Suivi.A_SUIVRE, PresenceCalcul.suivi(4, 0, 10, S));
        assertEquals(Suivi.A_SUIVRE, PresenceCalcul.suivi(0, 2, 10, S));
        assertEquals(Suivi.ABSENT_TOUT_LE_MOIS, PresenceCalcul.suivi(0, 1, 0, S));
        assertEquals(Suivi.NORMAL, PresenceCalcul.suivi(0, 0, 0, S));
        assertEquals(Suivi.NORMAL, PresenceCalcul.suivi(3, 1, 10, S));
    }

    @Test
    void lesMotifsDeConge() {
        assertEquals("Congé maternité", PresenceCalcul.motifConge("MATERNITE"));
        assertEquals("Permission accordée", PresenceCalcul.motifConge("EXCEPTIONNEL"));
    }

    @Test
    void premiereArriveeEtDernierDepart() {
        UUID e = UUID.randomUUID();
        List<LigneJour> l = ReleveHoraireService.consolider(List.of(
                new Releve(e, LocalDateTime.of(2026, 12, 10, 12, 30)),
                new Releve(e, LocalDateTime.of(2026, 12, 10, 7, 58)),
                new Releve(e, LocalDateTime.of(2026, 12, 10, 17, 40)),
                new Releve(e, LocalDateTime.of(2026, 12, 11, 8, 2))));
        assertEquals(2, l.size());
        assertEquals(LocalTime.of(7, 58), l.get(0).arrivee());
        assertEquals(LocalTime.of(17, 40), l.get(0).depart());
        // Un seul relevé : une arrivée, pas de départ.
        assertEquals(LocalTime.of(8, 2), l.get(1).arrivee());
        assertNull(l.get(1).depart());
    }

    @Test
    void lectureDesDatesEtDesHeures() {
        assertEquals(J, PresencesService.lireDate("10/12/2026"));
        assertEquals(J, PresencesService.lireDate("2026-12-10"));
        assertNull(PresencesService.lireDate("32/12/2026"));
        assertEquals(LocalTime.of(8, 5), PresencesService.lireHeure("8:05"));
        assertEquals(LocalTime.of(8, 5), PresencesService.lireHeure("08h05"));
        assertEquals(LocalTime.of(17, 40), PresencesService.lireHeure("17:40:00"));
        assertNull(PresencesService.lireHeure(" "));
        assertThrows(IllegalArgumentException.class, () -> PresencesService.lireHeure("25:00"));
    }

    @Test
    void compteursDuMois() {
        PresencesService.Compteurs c = PresencesService.compter(List.of(
                PresenceCalcul.journee(J, null, new Pointage(LocalTime.of(8, 35), null), H),
                PresenceCalcul.journee(J.plusDays(1), null, new Pointage(LocalTime.of(8, 57), null), H),
                PresenceCalcul.journee(J.plusDays(4), null, new Pointage(LocalTime.of(7, 50), null), H),
                PresenceCalcul.journee(J.plusDays(5), null, null, H)));
        assertEquals(1, c.aLHeure());
        assertEquals(2, c.enRetard());
        assertEquals(1, c.absent());
        assertEquals(46, c.retardMoyen());
    }

    @Test
    void unJustificatifValideSurUneAbsenceLaRendJustifiee() {
        Journee absence = PresenceCalcul.journee(J, null, null, H);
        Journee j = absence.avec(new JustificatifJour(UUID.randomUUID(), "VALIDE", "Rendez-vous médical", null, true));
        assertEquals(StatutPresence.JUSTIFIE, j.statut());
        assertEquals("Rendez-vous médical", j.motif());
        assertTrue(j.justifie());
        assertFalse(PresencesService.peutDeposer(j));
    }

    @Test
    void unJustificatifEnAttenteOuRefuseLaisseLeJourANon() {
        Journee absence = PresenceCalcul.journee(J, null, null, H);
        Journee attente = absence.avec(new JustificatifJour(UUID.randomUUID(), "EN_ATTENTE", "Panne", null, false));
        assertEquals(StatutPresence.ABSENT, attente.statut());
        assertFalse(attente.justifie());
        assertFalse(PresencesService.peutDeposer(attente));
        Journee refuse = absence.avec(new JustificatifJour(UUID.randomUUID(), "REFUSE", "Panne", "Sans pièce", false));
        assertFalse(refuse.justifie());
        assertTrue(PresencesService.peutDeposer(refuse));
    }

    @Test
    void unRetardJustifieNeComptePlusPourLeSeuilMaisResteDansLaPonctualite() {
        JustificatifJour ok = new JustificatifJour(UUID.randomUUID(), "VALIDE", "Embouteillage", null, false);
        List<Journee> jours = new java.util.ArrayList<>();
        for (int i = 0; i < 4; i++) {
            Journee r = PresenceCalcul.journee(J.plusDays(i), null, new Pointage(LocalTime.of(8, 40), null), H);
            jours.add(i == 0 ? r.avec(ok) : r);
        }
        PresencesService.Compteurs c = PresencesService.compter(jours);
        assertEquals(4, c.enRetard());
        assertEquals(1, c.retardsJustifies());
        assertEquals(Suivi.NORMAL, c.suivi(S));
        assertEquals(0, PresenceCalcul.ponctualite(c.aLHeure(), c.enRetard()));
        assertTrue(jours.get(0).justifie());
        assertEquals(StatutPresence.EN_RETARD, jours.get(0).statut());
    }
}
