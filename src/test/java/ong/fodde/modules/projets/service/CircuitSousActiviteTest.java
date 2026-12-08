package ong.fodde.modules.projets.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import ong.fodde.modules.auth.entity.Role;
import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.auth.repository.UserRepository;
import ong.fodde.modules.circuits.entity.StatutEtape;
import ong.fodde.modules.circuits.entity.TypeCircuit;
import ong.fodde.modules.circuits.service.MoteurEnMemoire;
import ong.fodde.modules.projets.entity.Activite;
import ong.fodde.modules.projets.entity.StatutValidationActivite;
import ong.fodde.modules.projets.repository.ActiviteRepository;
import ong.fodde.modules.projets.repository.PerimetreRepository;
import ong.fodde.modules.projets.repository.PieceActiviteRepository;
import ong.fodde.modules.projets.repository.ProjetRepository;
import ong.fodde.modules.projets.repository.SousActiviteLigneRepository;
import ong.fodde.shared.exception.BusinessException;

/** Circuit des sous-activités branché sur le moteur : soumission, RP, RAF, renvoi, étape sautée. */
class CircuitSousActiviteTest {

    private final MoteurEnMemoire moteur = new MoteurEnMemoire();
    private final ActiviteRepository activites = mock(ActiviteRepository.class);
    private final SousActiviteLigneRepository lignes = mock(SousActiviteLigneRepository.class);
    private final ong.fodde.modules.financier.service.AvanceService avanceService =
            mock(ong.fodde.modules.financier.service.AvanceService.class);
    private final SousActiviteService service = new SousActiviteService(activites, mock(ProjetRepository.class),
            mock(UserRepository.class), mock(PerimetreRepository.class), mock(PieceActiviteRepository.class),
            lignes, moteur.service, avanceService);

    private final User agent = compte("ROLE_SUPERVISEUR");
    private final User rp = compte("ROLE_RESPONSABLE_PROGRAMMES");
    private final User raf = compte("ROLE_RAF");
    private final Activite parent = new Activite();

    CircuitSousActiviteTest() {
        parent.setId(UUID.randomUUID());
        parent.setTitre("Activité");
        when(activites.findById(parent.getId())).thenReturn(Optional.of(parent));
        when(activites.save(any(Activite.class))).thenAnswer(i -> i.getArgument(0));
    }

    private static User compte(String role) {
        User u = new User();
        u.setId(UUID.randomUUID());
        Role r = new Role();
        r.setNom(role);
        u.setRoles(Set.of(r));
        return u;
    }

    /** Soumission comme ActiviteService.creerActivite : circuit ouvert, statut selon l'étape attendue. */
    private Activite soumettre(User auteur) {
        Activite a = new Activite();
        a.setId(UUID.randomUUID());
        a.setParentId(parent.getId());
        a.setProjetId(UUID.randomUUID());
        a.setTitre("Dotation carburant");
        a.setCreatedBy(auteur.getId());
        a.setStatutValidation(StatutValidationActivite.SOUMISE);
        when(activites.findById(a.getId())).thenReturn(Optional.of(a));
        boolean chezLeRp = moteur.service.ouvrir(TypeCircuit.SOUS_ACTIVITE, a.getId(), auteur, "DEMANDE").stream()
                .anyMatch(e -> "ROLE_RESPONSABLE_PROGRAMMES".equals(e.getRoleValideur()));
        if (!chezLeRp) {
            a.setStatutValidation(StatutValidationActivite.VALIDEE_RP);
        }
        return a;
    }

    @Test
    void soumissionPuisRpPuisRaf() {
        Activite a = soumettre(agent);
        assertThrows(AccessDeniedException.class, () -> service.valider(a.getId(), raf), "la RAF attend le RP");
        assertEquals(StatutValidationActivite.VALIDEE_RP, service.validerRp(a.getId(), rp).statutValidation());
        assertEquals(rp.getId(), a.getValideRpPar());
        assertTrue(moteur.service.peutDecider(raf, TypeCircuit.SOUS_ACTIVITE, a.getId()));
        assertEquals(StatutValidationActivite.VALIDEE_RAF, service.valider(a.getId(), raf).statutValidation());
        assertEquals(raf.getId(), a.getValideeParRaf());
        assertTrue(moteur.service.enAttente(TypeCircuit.SOUS_ACTIVITE, a.getId()).isEmpty());
    }

    @Test
    void renvoiParLaRafAvecMotif() {
        Activite a = soumettre(agent);
        service.validerRp(a.getId(), rp);
        assertThrows(BusinessException.class, () -> service.renvoyer(a.getId(), " ", raf));
        assertEquals(StatutValidationActivite.RENVOYEE, service.renvoyer(a.getId(), "Budget à revoir", raf).statutValidation());
        assertEquals("Budget à revoir", a.getMotifValidation());
        assertTrue(moteur.service.enAttente(TypeCircuit.SOUS_ACTIVITE, a.getId()).isEmpty());
        assertThrows(BusinessException.class, () -> service.valider(a.getId(), raf));
    }

    @Test
    void laSousActiviteDuRpSauteSonEtapeEtVaALaRaf() {
        Activite a = soumettre(rp);
        assertEquals(StatutValidationActivite.VALIDEE_RP, a.getStatutValidation());
        assertTrue(moteur.base.stream().anyMatch(e -> e.getStatut() == StatutEtape.SAUTEE));
        assertThrows(AccessDeniedException.class, () -> service.valider(a.getId(), rp));
        assertEquals(StatutValidationActivite.VALIDEE_RAF, service.validerRaf(a.getId(), raf).statutValidation());
    }

    @Test
    void laRafNeValidePasSaPropreSousActivite() {
        Activite a = soumettre(raf);
        service.validerRp(a.getId(), rp);
        // Étape RAF sautée : la validation du RP termine le circuit.
        assertEquals(StatutValidationActivite.VALIDEE_RAF, a.getStatutValidation());
    }

    @Test
    void uneSousActiviteSansCircuitEstReprisALaPremiereDecision() {
        Activite a = new Activite();
        a.setId(UUID.randomUUID());
        a.setParentId(parent.getId());
        a.setProjetId(UUID.randomUUID());
        a.setStatutValidation(StatutValidationActivite.SOUMISE);
        when(activites.findById(a.getId())).thenReturn(Optional.of(a));
        assertEquals(StatutValidationActivite.VALIDEE_RP, service.validerRp(a.getId(), rp).statutValidation());
    }

    @Test
    void deblocageDesFondsApresValidationSeulement() {
        Activite a = soumettre(agent);
        a.setResponsableId(agent.getId());
        a.setCode("SA-DEMO-01");
        assertThrows(BusinessException.class, () -> service.debloquerFonds(a.getId(), raf), "pas encore validée");
        service.validerRp(a.getId(), rp);
        service.validerRaf(a.getId(), raf);
        ong.fodde.modules.projets.entity.SousActiviteLigne l = new ong.fodde.modules.projets.entity.SousActiviteLigne();
        l.setMontant(new java.math.BigDecimal("450000"));
        when(lignes.findByActiviteIdInAndIsDeletedFalseOrderByCreatedAtAsc(any())).thenReturn(java.util.List.of(l));
        ong.fodde.modules.financier.entity.Avance avance = new ong.fodde.modules.financier.entity.Avance();
        avance.setId(UUID.randomUUID());
        when(avanceService.creerPourSousActivite(any(), any(), any(), any(), any(), any())).thenReturn(avance);
        assertEquals(avance.getId(), service.debloquerFonds(a.getId(), raf));
        org.mockito.Mockito.verify(avanceService).creerPourSousActivite(org.mockito.ArgumentMatchers.eq(a.getId()),
                org.mockito.ArgumentMatchers.eq(agent.getId()), any(),
                org.mockito.ArgumentMatchers.argThat(m -> m.compareTo(new java.math.BigDecimal("450000")) == 0),
                any(), org.mockito.ArgumentMatchers.eq(raf.getId()));
    }
}
