package ong.fodde.modules.rh.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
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
import ong.fodde.modules.historique.service.HistoriqueService;
import ong.fodde.modules.rh.dto.DemandeCongeRequest;
import ong.fodde.modules.rh.dto.DemandeCongeResponse;
import ong.fodde.modules.rh.entity.DemandeConge;
import ong.fodde.modules.rh.entity.Employe;
import ong.fodde.modules.rh.entity.StatutConge;
import ong.fodde.modules.rh.entity.TypeConge;
import ong.fodde.modules.rh.repository.DemandeCongeRepository;
import ong.fodde.modules.rh.repository.EmployeRepository;
import ong.fodde.shared.exception.BusinessException;

/**
 * Congés branchés sur le moteur (09/12/2026) : la RAF valide ; un congé de la RAF part au DE ;
 * refus avec motif ; jours ouvrés hors week-ends et jours fériés.
 */
class CircuitCongeTest {

    private static final LocalDate NOEL = LocalDate.of(2026, 12, 25);

    private final DemandeCongeRepository conges = mock(DemandeCongeRepository.class);
    private final EmployeRepository employes = mock(EmployeRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final CalendrierConges calendrier = mock(CalendrierConges.class);
    private final MoteurEnMemoire moteur = new MoteurEnMemoire();
    private final DemandeCongeService service = new DemandeCongeService(conges, employes,
            mock(HistoriqueService.class), moteur.service, calendrier, users);

    private final User agent = compte("ROLE_TECHNICIEN_TERRAIN");
    private final User raf = compte("ROLE_RAF");
    private final User de = compte("ROLE_SE");
    private final Employe ficheAgent = fiche(agent, 20);

    CircuitCongeTest() {
        moteur.etape(TypeCircuit.CONGE, 1, "ROLE_RAF", "Approbation du RAF");
        when(calendrier.joursOuvres(any(), any())).thenAnswer(i ->
                CalendrierConges.compter(i.getArgument(0), i.getArgument(1), Set.of(NOEL)));
        when(conges.save(any(DemandeConge.class))).thenAnswer(i -> {
            DemandeConge d = i.getArgument(0);
            if (d.getId() == null) d.setId(UUID.randomUUID());
            when(conges.findById(d.getId())).thenReturn(Optional.of(d));
            return d;
        });
        when(employes.findByUserId(raf.getId())).thenReturn(Optional.empty());
        when(employes.findByUserId(de.getId())).thenReturn(Optional.empty());
    }

    private User compte(String role) {
        User u = new User();
        u.setId(UUID.randomUUID());
        Role r = new Role();
        r.setNom(role);
        u.setRoles(Set.of(r));
        when(users.findById(u.getId())).thenReturn(Optional.of(u));
        return u;
    }

    private Employe fiche(User u, int solde) {
        Employe e = new Employe();
        e.setId(UUID.randomUUID());
        e.setUserId(u == null ? null : u.getId());
        e.setPrenom("Awa");
        e.setNom("Diallo");
        e.setSoldeConges(solde);
        if (u != null) {
            when(employes.findByUserId(u.getId())).thenReturn(Optional.of(e));
        }
        when(employes.findById(e.getId())).thenReturn(Optional.of(e));
        return e;
    }

    private static DemandeCongeRequest demande(UUID employeId, LocalDate debut, LocalDate fin) {
        return new DemandeCongeRequest(employeId, TypeConge.ANNUEL, debut, fin, "Repos", null);
    }

    /** Du mardi 1er au jeudi 3 décembre 2026 : 3 jours ouvrés. */
    private static DemandeCongeRequest troisJours(UUID employeId) {
        return demande(employeId, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 3));
    }

    @Test
    void lEmployeDemandeEtLaDemandeAttendLaRaf() {
        DemandeCongeResponse r = service.soumettreDemande(troisJours(null), agent);
        assertEquals(StatutConge.EN_ATTENTE, r.statut());
        assertEquals(ficheAgent.getId(), r.employeId());
        assertEquals(3, r.nbJours());
        assertEquals("ROLE_RAF", moteur.service.enAttente(TypeCircuit.CONGE, r.id()).get(0).getRoleValideur());
    }

    @Test
    void joursOuvresSansWeekEndNiJourFerie() {
        // jeudi 24 au lundi 28 décembre : 24 et 28 (25 férié, 26 et 27 week-end)
        DemandeCongeResponse r = service.soumettreDemande(
                demande(null, LocalDate.of(2026, 12, 24), LocalDate.of(2026, 12, 28)), agent);
        assertEquals(2, r.nbJours());
        assertThrows(BusinessException.class, () -> service.soumettreDemande(
                demande(null, LocalDate.of(2026, 12, 26), LocalDate.of(2026, 12, 27)), agent));
    }

    @Test
    void laRafValideEtLeCongeEstApprouve() {
        UUID id = service.soumettreDemande(troisJours(null), agent).id();
        DemandeCongeResponse r = service.valider(id, raf);
        assertEquals(StatutConge.APPROUVE, r.statut());
        assertEquals(raf.getId(), r.valideParRaf());
        assertEquals(17, ficheAgent.getSoldeConges());
        assertTrue(moteur.service.enAttente(TypeCircuit.CONGE, id).isEmpty());
    }

    @Test
    void seuleLaRafValide() {
        UUID id = service.soumettreDemande(troisJours(null), agent).id();
        assertThrows(AccessDeniedException.class, () -> service.valider(id, de));
        assertThrows(AccessDeniedException.class, () -> service.valider(id, agent));
    }

    @Test
    void leSoldeNegatifNEmpechePasLaDemande() {
        DemandeCongeResponse r = service.soumettreDemande(
                demande(null, LocalDate.of(2026, 11, 2), LocalDate.of(2026, 12, 4)), agent);
        assertTrue(r.nbJours() > 20);
    }

    @Test
    void laRafSaisitPourUnEmployeEtValide() {
        DemandeCongeResponse r = service.soumettreDemande(troisJours(ficheAgent.getId()), raf);
        assertEquals(StatutConge.EN_ATTENTE, r.statut());
        assertEquals(StatutConge.APPROUVE, service.valider(r.id(), raf).statut());
    }

    @Test
    void employeSansCompteSaisiParLaRaf() {
        Employe sansCompte = fiche(null, 30);
        UUID id = service.soumettreDemande(troisJours(sansCompte.getId()), raf).id();
        assertEquals(StatutConge.APPROUVE, service.valider(id, raf).statut());
    }

    @Test
    void unEmployeNePeutPasDemanderPourUnAutre() {
        User autre = compte("ROLE_COMPTABLE");
        fiche(autre, 10);
        assertThrows(AccessDeniedException.class, () -> service.soumettreDemande(troisJours(ficheAgent.getId()), autre));
    }

    @Test
    void sansFicheLieeLaDemandeEstRefusee() {
        User sansFiche = compte("ROLE_COMPTABLE");
        when(employes.findByUserId(sansFiche.getId())).thenReturn(Optional.empty());
        assertThrows(BusinessException.class, () -> service.soumettreDemande(troisJours(null), sansFiche));
    }

    @Test
    void leRefusExigeUnMotifEtLaBonnePersonne() {
        User comptable = compte("ROLE_COMPTABLE");
        UUID id = service.soumettreDemande(troisJours(null), agent).id();
        assertThrows(BusinessException.class, () -> service.rejeter(id, raf, " "));
        assertThrows(AccessDeniedException.class, () -> service.rejeter(id, comptable, "Période chargée"));
        DemandeCongeResponse r = service.rejeter(id, raf, "Période chargée");
        assertEquals(StatutConge.REJETE, r.statut());
        assertEquals("Période chargée", r.motifRejet());
        assertThrows(BusinessException.class, () -> service.valider(id, raf));
    }

    @Test
    void lAnnulationFermeLeCircuit() {
        User comptable = compte("ROLE_COMPTABLE");
        UUID id = service.soumettreDemande(troisJours(null), agent).id();
        assertThrows(AccessDeniedException.class, () -> service.annuler(id, comptable));
        assertEquals(StatutConge.ANNULE, service.annuler(id, agent).statut());
        assertTrue(moteur.base.stream().allMatch(e -> e.getStatut() == StatutEtape.ANNULEE));
    }

    @Test
    void leCongeDeLaRafPartAuDe() {
        Employe ficheRaf = fiche(raf, 30);
        UUID id = service.soumettreDemande(troisJours(null), raf).id();
        assertEquals(ficheRaf.getId(), conges.findById(id).orElseThrow().getEmployeId());
        assertEquals("ROLE_SE", moteur.service.enAttente(TypeCircuit.CONGE, id).get(0).getRoleValideur());
        assertThrows(AccessDeniedException.class, () -> service.valider(id, raf));
        assertEquals(StatutConge.APPROUVE, service.valider(id, de).statut());
    }

    @Test
    void ligneDeLaPageAValider() {
        UUID id = service.soumettreDemande(troisJours(null), agent).id();
        var ligne = service.ligneAValider(id).orElseThrow();
        assertEquals("Awa Diallo", ligne.demandeur());
        assertEquals(3, ligne.dureeJours());
    }
}
