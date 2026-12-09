package ong.fodde.modules.financier.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import ong.fodde.modules.auth.entity.Role;
import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.auth.repository.UserRepository;
import ong.fodde.modules.circuits.entity.StatutEtape;
import ong.fodde.modules.circuits.entity.TypeCircuit;
import ong.fodde.modules.circuits.service.MoteurEnMemoire;
import ong.fodde.modules.financier.entity.Depense;
import ong.fodde.modules.financier.entity.LigneBudgetaire;
import ong.fodde.modules.financier.entity.StatutDepense;
import ong.fodde.modules.financier.repository.DepenseRepository;
import ong.fodde.modules.financier.repository.LigneBudgetaireRepository;
import ong.fodde.modules.financier.repository.PieceJustificativeRepository;
import ong.fodde.modules.historique.service.HistoriqueService;
import ong.fodde.modules.projets.repository.ProjetRepository;
import ong.fodde.shared.securite.AccesPersonnel;

/** Le circuit DEPENSE du moteur suit les statuts de la dépense : « À valider » reste juste. */
class CircuitDepenseTest {

    private final MoteurEnMemoire moteur = new MoteurEnMemoire();
    private final DepenseRepository depenses = mock(DepenseRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final LigneBudgetaireRepository lignes = mock(LigneBudgetaireRepository.class);
    private final DepenseService service = new DepenseService(depenses, lignes, mock(ProjetRepository.class), users,
            mock(PieceJustificativeRepository.class), mock(HistoriqueService.class), mock(AccesPersonnel.class),
            new BigDecimal("100000"));

    private final User comptable = compte("ROLE_COMPTABLE");
    private final User raf = compte("ROLE_RAF");
    private final User se = compte("ROLE_SE");

    @BeforeEach
    void preparer() {
        moteur.etape(TypeCircuit.DEPENSE, 1, "ROLE_RAF", "Vérification du RAF");
        moteur.etape(TypeCircuit.DEPENSE, 2, "ROLE_SE", "Validation du Directeur exécutif");
        service.setCircuits(moteur.service);
        when(users.findById(comptable.getId())).thenReturn(Optional.of(comptable));
        when(lignes.findById(any())).thenReturn(Optional.of(new LigneBudgetaire()));
    }

    private static User compte(String role) {
        User u = new User();
        u.setId(UUID.randomUUID());
        Role r = new Role();
        r.setNom(role);
        u.setRoles(Set.of(r));
        return u;
    }

    private UUID soumise() {
        Depense d = new Depense();
        UUID id = UUID.randomUUID();
        d.setId(id);
        d.setMontant(new BigDecimal("50000"));
        d.setStatut(StatutDepense.BROUILLON);
        d.setLigneBudgetaireId(UUID.randomUUID());
        d.setSaisiParId(comptable.getId());
        when(depenses.findById(id)).thenReturn(Optional.of(d));
        when(depenses.save(any())).thenAnswer(i -> i.getArgument(0));
        service.changerStatut(id, StatutDepense.SOUMISE, comptable.getId(), null);
        return id;
    }

    @Test
    void laSoumissionMetLaDepenseChezLeRaf() {
        UUID id = soumise();
        assertEquals(1, moteur.service.aValider(raf).size());
        assertTrue(moteur.service.aValider(se).isEmpty());
        assertEquals(id, moteur.service.aValider(raf).get(0).demandeId());
    }

    @Test
    void leRejetRetireLaDepenseDeLaListe() {
        UUID id = soumise();
        service.changerStatut(id, StatutDepense.REJETEE, raf.getId(), "Facture illisible");
        assertTrue(moteur.service.aValider(raf).isEmpty());
        assertTrue(moteur.service.etapes(TypeCircuit.DEPENSE, id).stream()
                .noneMatch(e -> e.getStatut() == StatutEtape.EN_ATTENTE));
    }

    @Test
    void laVerificationPasseLaDepenseAuSe() {
        UUID id = soumise();
        service.changerStatut(id, StatutDepense.VERIFIEE, raf.getId(), null);
        assertTrue(moteur.service.aValider(raf).isEmpty());
        assertEquals(1, moteur.service.aValider(se).size());
        service.changerStatut(id, StatutDepense.VALIDEE, se.getId(), null);
        assertTrue(moteur.service.aValider(se).isEmpty());
    }

    @Test
    void lAnnulationFermeLeCircuit() {
        UUID id = soumise();
        service.annulerDepense(id, "Doublon", comptable.getId());
        assertTrue(moteur.service.aValider(raf).isEmpty());
    }

    @Test
    void uneNouvelleSoumissionApresRejetRouvreLeCircuit() {
        UUID id = soumise();
        service.changerStatut(id, StatutDepense.REJETEE, raf.getId(), "Montant faux");
        service.changerStatut(id, StatutDepense.BROUILLON, comptable.getId(), null);
        service.changerStatut(id, StatutDepense.SOUMISE, comptable.getId(), null);
        assertEquals(1, moteur.service.aValider(raf).size());
    }
}
