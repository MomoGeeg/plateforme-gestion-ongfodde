package ong.fodde.modules.circuits.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import ong.fodde.modules.auth.entity.Role;
import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.circuits.entity.CircuitValidation;
import ong.fodde.modules.circuits.entity.EtapeDemande;
import ong.fodde.modules.circuits.entity.StatutEtape;
import ong.fodde.modules.circuits.entity.TypeCircuit;
import ong.fodde.modules.circuits.repository.CircuitValidationRepository;
import ong.fodde.modules.circuits.repository.EtapeDemandeRepository;
import ong.fodde.shared.exception.BusinessException;

/** Moteur des circuits : valeurs par défaut du 07/12/2026, sans seuil. */
class CircuitValidationServiceTest {

    private static final String RP = "ROLE_RESPONSABLE_PROGRAMMES";
    private static final String RAF = "ROLE_RAF";
    private static final String SE = "ROLE_SE";

    private final List<CircuitValidation> config = new ArrayList<>();
    private final List<EtapeDemande> base = new ArrayList<>();
    private final CircuitValidationService service;

    private final User agent = compte("ROLE_TECHNICIEN_TERRAIN");
    private final User rp = compte(RP);
    private final User raf = compte(RAF);
    private final User de = compte(SE);

    CircuitValidationServiceTest() {
        CircuitValidationRepository circuits = mock(CircuitValidationRepository.class);
        EtapeDemandeRepository etapes = mock(EtapeDemandeRepository.class);
        when(circuits.findByActifTrueAndIsDeletedFalse()).thenAnswer(i -> config.stream().filter(CircuitValidation::isActif).toList());
        when(etapes.findByTypeDemandeAndDemandeId(any(), any())).thenAnswer(i -> base.stream()
                .filter(e -> e.getTypeDemande() == i.getArgument(0) && e.getDemandeId().equals(i.getArgument(1)))
                .collect(Collectors.toCollection(ArrayList::new)));
        when(etapes.findByStatutAndRoleValideurIn(any(), anyCollection())).thenAnswer(i -> {
            Collection<String> roles = i.getArgument(1);
            return base.stream().filter(e -> e.getStatut() == i.getArgument(0) && roles.contains(e.getRoleValideur())).toList();
        });
        when(etapes.save(any(EtapeDemande.class))).thenAnswer(i -> garder(i.getArgument(0)));
        when(etapes.saveAll(any())).thenAnswer(i -> {
            Iterable<EtapeDemande> l = i.getArgument(0);
            l.forEach(this::garder);
            return l;
        });
        service = new CircuitValidationService(circuits, etapes);

        etape(TypeCircuit.SOUS_ACTIVITE, "DEMANDE", 1, RP, "Validation du RP");
        etape(TypeCircuit.SOUS_ACTIVITE, "DEMANDE", 2, RAF, "Validation du RAF");
        etape(TypeCircuit.MISSION, "DEMANDE", 1, RAF, "Validation du RAF");
        etape(TypeCircuit.MISSION, "DEMANDE", 2, SE, "Validation du Directeur exécutif");
        etape(TypeCircuit.ACHAT, "DEMANDE", 1, RP, "Validation du RP");
        etape(TypeCircuit.ACHAT, "DEMANDE", 1, RAF, "Validation du RAF");
        etape(TypeCircuit.ACHAT, "BON_COMMANDE", 1, RAF, "Vérification du bon par le RAF");
        etape(TypeCircuit.ACHAT, "BON_COMMANDE", 2, SE, "Vérification du bon par le Directeur exécutif");
        etape(TypeCircuit.CONGE, "DEMANDE", 1, RAF, "Approbation du RAF");
        etape(TypeCircuit.JUSTIFICATIF, "DEMANDE", 1, SE, "Validation du Directeur exécutif");
        CircuitValidation de = etape(TypeCircuit.TOUS, "DEMANDE", 1, SE, "Validation du Directeur exécutif");
        de.setRepli(true);
        CircuitValidation controle = etape(TypeCircuit.TOUS, "DEMANDE", 1, RAF, "Contrôle financier");
        controle.setRepli(true);
        controle.setRoleDemandeur(SE);
    }

    private EtapeDemande garder(EtapeDemande e) {
        if (e.getId() == null) {
            e.setId(UUID.randomUUID());
        }
        if (base.stream().noneMatch(x -> x == e)) {
            base.add(e);
        }
        return e;
    }

    private CircuitValidation etape(TypeCircuit type, String phase, int ordre, String role, String libelle) {
        CircuitValidation c = new CircuitValidation();
        c.setTypeDemande(type);
        c.setPhase(phase);
        c.setOrdre(ordre);
        c.setRoleValideur(role);
        c.setLibelle(libelle);
        config.add(c);
        return c;
    }

    private static User compte(String... roles) {
        User u = new User();
        u.setId(UUID.randomUUID());
        u.setRoles(Arrays.stream(roles).map(n -> {
            Role r = new Role();
            r.setNom(n);
            return r;
        }).collect(Collectors.toSet()));
        return u;
    }

    private static Set<String> roles(List<EtapeDemande> l) {
        return l.stream().map(EtapeDemande::getRoleValideur).collect(Collectors.toSet());
    }

    // ── Circuits par défaut ────────────────────────────────

    @Test
    void sousActiviteRpPuisRaf() {
        UUID id = UUID.randomUUID();
        assertEquals(Set.of(RP), roles(service.ouvrir(TypeCircuit.SOUS_ACTIVITE, id, agent, "DEMANDE")));
        assertThrows(AccessDeniedException.class, () -> service.valider(TypeCircuit.SOUS_ACTIVITE, id, raf, null));
        CircuitValidationService.Avancement a = service.valider(TypeCircuit.SOUS_ACTIVITE, id, rp, null);
        assertFalse(a.terminee());
        assertEquals(Set.of(RAF), roles(a.enAttente()));
        assertTrue(service.valider(TypeCircuit.SOUS_ACTIVITE, id, raf, null).terminee());
    }

    @Test
    void missionRafPuisDirecteurSansSeuil() {
        UUID id = UUID.randomUUID();
        service.ouvrir(TypeCircuit.MISSION, id, agent, "DEMANDE");
        assertFalse(service.valider(TypeCircuit.MISSION, id, raf, null).terminee());
        assertTrue(service.valider(TypeCircuit.MISSION, id, de, null).terminee());
    }

    @Test
    void achatRpEtRafEnParallelepuisBonRafPuisDirecteur() {
        UUID id = UUID.randomUUID();
        assertEquals(Set.of(RP, RAF), roles(service.ouvrir(TypeCircuit.ACHAT, id, agent, "DEMANDE")));
        CircuitValidationService.Avancement a = service.valider(TypeCircuit.ACHAT, id, raf, null);
        assertFalse(a.terminee());
        assertEquals(Set.of(RP), roles(a.enAttente()));
        assertTrue(service.valider(TypeCircuit.ACHAT, id, rp, null).terminee());

        assertEquals(Set.of(RAF), roles(service.ouvrir(TypeCircuit.ACHAT, id, agent, "BON_COMMANDE")));
        assertFalse(service.valider(TypeCircuit.ACHAT, id, raf, null).terminee());
        assertTrue(service.valider(TypeCircuit.ACHAT, id, de, null).terminee());
    }

    // ── Personne ne valide sa propre demande ───────────────

    @Test
    void laMissionDuRafSauteSonEtapeEtVaAuDirecteur() {
        UUID id = UUID.randomUUID();
        assertEquals(Set.of(SE), roles(service.ouvrir(TypeCircuit.MISSION, id, raf, "DEMANDE")));
        assertTrue(base.stream().anyMatch(e -> e.getStatut() == StatutEtape.SAUTEE && RAF.equals(e.getRoleValideur())));
        assertThrows(AccessDeniedException.class, () -> service.valider(TypeCircuit.MISSION, id, raf, null));
        assertTrue(service.valider(TypeCircuit.MISSION, id, de, null).terminee());
    }

    @Test
    void leCongeDuRafPasseAuDirecteurParLeRepli() {
        UUID id = UUID.randomUUID();
        assertEquals(Set.of(SE), roles(service.ouvrir(TypeCircuit.CONGE, id, raf, "DEMANDE")));
    }

    @Test
    void laSousActiviteDuRpVaDirectementAuRaf() {
        UUID id = UUID.randomUUID();
        assertEquals(Set.of(RAF), roles(service.ouvrir(TypeCircuit.SOUS_ACTIVITE, id, rp, "DEMANDE")));
    }

    @Test
    void lAchatDuRpNAttendQueLeRaf() {
        UUID id = UUID.randomUUID();
        assertEquals(Set.of(RAF), roles(service.ouvrir(TypeCircuit.ACHAT, id, rp, "DEMANDE")));
        assertTrue(service.valider(TypeCircuit.ACHAT, id, raf, null).terminee());
    }

    @Test
    void lesDemandesDuDirecteurPassentAuControleFinancierDuRaf() {
        UUID id = UUID.randomUUID();
        List<EtapeDemande> attente = service.ouvrir(TypeCircuit.JUSTIFICATIF, id, de, "DEMANDE");
        assertEquals(Set.of(RAF), roles(attente));
        assertEquals("Contrôle financier", attente.get(0).getLibelle());
        UUID mission = UUID.randomUUID();
        assertEquals(Set.of(RAF), roles(service.ouvrir(TypeCircuit.MISSION, mission, de, "DEMANDE")));
        assertTrue(service.valider(TypeCircuit.MISSION, mission, raf, null).terminee());
    }

    @Test
    void unCompteAPlusieursRolesNeDecidePasSaPropreDemande() {
        User rpEtRaf = compte(RP, RAF);
        UUID id = UUID.randomUUID();
        List<EtapeDemande> attente = service.ouvrir(TypeCircuit.ACHAT, id, rpEtRaf, "DEMANDE");
        assertEquals(Set.of(SE), roles(attente), "RP et RAF sautés : repli sur le Directeur exécutif");
        assertThrows(AccessDeniedException.class, () -> service.valider(TypeCircuit.ACHAT, id, rpEtRaf, null));
    }

    // ── Rejet, renvoi, nouvelle soumission ─────────────────

    @Test
    void rejetAvecMotifFermeLesAutresEtapes() {
        UUID id = UUID.randomUUID();
        service.ouvrir(TypeCircuit.ACHAT, id, agent, "DEMANDE");
        assertThrows(BusinessException.class, () -> service.rejeter(TypeCircuit.ACHAT, id, rp, " "));
        service.rejeter(TypeCircuit.ACHAT, id, rp, "Hors budget");
        assertTrue(service.enAttente(TypeCircuit.ACHAT, id).isEmpty());
        assertThrows(BusinessException.class, () -> service.valider(TypeCircuit.ACHAT, id, raf, null));
    }

    @Test
    void renvoiPuisNouvelleSoumissionRepartDuDebut() {
        UUID id = UUID.randomUUID();
        service.ouvrir(TypeCircuit.SOUS_ACTIVITE, id, agent, "DEMANDE");
        service.valider(TypeCircuit.SOUS_ACTIVITE, id, rp, null);
        service.renvoyer(TypeCircuit.SOUS_ACTIVITE, id, raf, "Budget à revoir");
        assertTrue(service.enAttente(TypeCircuit.SOUS_ACTIVITE, id).isEmpty());
        assertEquals(Set.of(RP), roles(service.ouvrir(TypeCircuit.SOUS_ACTIVITE, id, agent, "DEMANDE")));
        assertEquals(1, service.etapes(TypeCircuit.SOUS_ACTIVITE, id).stream()
                .filter(e -> e.getStatut() == StatutEtape.RENVOYEE).count());
    }

    // ── Ce qui attend chacun ───────────────────────────────

    @Test
    void aValiderNeMontreQueLEtapeCouranteEtJamaisSesPropresDemandes() {
        UUID sa = UUID.randomUUID();
        service.ouvrir(TypeCircuit.SOUS_ACTIVITE, sa, agent, "DEMANDE");
        UUID missionRaf = UUID.randomUUID();
        service.ouvrir(TypeCircuit.MISSION, missionRaf, raf, "DEMANDE");
        UUID mission = UUID.randomUUID();
        service.ouvrir(TypeCircuit.MISSION, mission, agent, "DEMANDE");

        assertEquals(List.of(mission), service.aValider(raf).stream().map(CircuitValidationService.DemandeAValider::demandeId).toList(),
                "la sous-activité attend d'abord le RP ; la mission du RAF ne lui est pas soumise");
        assertEquals(Set.of(missionRaf), service.aValider(de).stream()
                .map(CircuitValidationService.DemandeAValider::demandeId).collect(Collectors.toSet()));
        assertTrue(service.peutDecider(rp, TypeCircuit.SOUS_ACTIVITE, sa));
        assertFalse(service.peutDecider(raf, TypeCircuit.SOUS_ACTIVITE, sa));
    }

    @Test
    void sansCircuitActifLaSoumissionEstRefusee() {
        config.removeIf(c -> c.getTypeDemande() == TypeCircuit.CONGE);
        assertThrows(BusinessException.class, () -> service.ouvrir(TypeCircuit.CONGE, UUID.randomUUID(), agent, "DEMANDE"));
    }
}
