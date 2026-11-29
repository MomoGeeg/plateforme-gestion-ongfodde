package ong.fodde.modules.acquisitions.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import ong.fodde.modules.acquisitions.dto.AcquisitionRequest;
import ong.fodde.modules.acquisitions.dto.AcquisitionResponse;
import ong.fodde.modules.acquisitions.dto.BonCommandeRequest;
import ong.fodde.modules.acquisitions.entity.Acquisition;
import ong.fodde.modules.acquisitions.entity.CategorieAcquisition;
import ong.fodde.modules.acquisitions.entity.StatutAcquisition;
import ong.fodde.modules.acquisitions.repository.AcquisitionRepository;
import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.auth.repository.UserRepository;
import ong.fodde.modules.rh.repository.EmployeRepository;
import ong.fodde.modules.historique.service.HistoriqueService;
import ong.fodde.modules.projets.entity.Projet;
import ong.fodde.modules.projets.repository.PerimetreRepository;
import ong.fodde.modules.projets.repository.ProjetRepository;
import ong.fodde.shared.exception.BusinessException;
import ong.fodde.shared.securite.AccesPersonnel;

/** Circuit d'une acquisition : double validation RP et RAF, bon du comptable, vérification RAF et Directeur exécutif. */
class AcquisitionCircuitTest {

    private final AcquisitionRepository acquisitions = mock(AcquisitionRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final ProjetRepository projets = mock(ProjetRepository.class);
    private final PerimetreRepository perimetres = mock(PerimetreRepository.class);
    private final AcquisitionService service = new AcquisitionService(acquisitions, users, projets,
            mock(HistoriqueService.class), new AccesPersonnel(mock(EmployeRepository.class)), perimetres);

    private final UUID projetId = UUID.randomUUID();
    private User demandeur;
    private UUID rp;
    private UUID raf;
    private UUID comptable;
    private UUID directeur;
    private UUID acquisitionId;

    @BeforeEach
    void preparer() {
        demandeur = new User();
        demandeur.setId(UUID.randomUUID());
        rp = UUID.randomUUID();
        raf = UUID.randomUUID();
        comptable = UUID.randomUUID();
        directeur = UUID.randomUUID();
        when(projets.findById(projetId)).thenReturn(Optional.of(new Projet()));
        when(acquisitions.save(any())).thenAnswer(i -> {
            Acquisition a = i.getArgument(0);
            if (a.getId() == null) {
                a.setId(UUID.randomUUID());
            }
            return a;
        });
        AcquisitionRequest demande = new AcquisitionRequest("Ordinateur", null, CategorieAcquisition.INFORMATIQUE,
                projetId, new BigDecimal("450000"), LocalDate.of(2026, 12, 1), null, null);
        acquisitionId = service.creerAcquisition(demande, demandeur).id();
    }


    /** Recharge l'acquisition créée dans la base simulée pour la suite du scénario. */
    private Acquisition charger() {
        Acquisition a = new Acquisition();
        when(acquisitions.findById(acquisitionId)).thenReturn(Optional.of(a));
        return a;
    }

    private Acquisition enAttente() {
        return charger();
    }

    @Test
    void toutUtilisateurPeutDemanderUneAcquisition() {
        AcquisitionResponse r = service.creerAcquisition(new AcquisitionRequest("Arrosoirs", null,
                CategorieAcquisition.MATERIEL_AGRICOLE, projetId, new BigDecimal("75000"),
                LocalDate.of(2026, 12, 1), null, null), demandeur);
        assertEquals(StatutAcquisition.EN_ATTENTE, r.statut());
    }

    @Test
    void laValidationDuRpSeuleNApprouvePas() {
        Acquisition a = enAttente();
        AcquisitionResponse r = service.validerParRp(acquisitionId, rp);
        assertEquals(StatutAcquisition.EN_ATTENTE, r.statut());
        assertTrue(r.valideRp());
        assertFalse(r.valideRaf());
        assertFalse(a.isValideRaf());
    }

    @Test
    void lesValidationsDuRpEtDuRafApprouventLAcquisition() {
        enAttente();
        service.validerParRp(acquisitionId, rp);
        AcquisitionResponse r = service.validerParRaf(acquisitionId, raf);
        assertEquals(StatutAcquisition.APPROUVEE, r.statut());
    }

    @Test
    void uneMemeValidationNeSeRepetePas() {
        enAttente();
        service.validerParRp(acquisitionId, rp);
        assertThrows(BusinessException.class, () -> service.validerParRp(acquisitionId, rp));
    }

    @Test
    void leRejetAvantApprobationExigeUnMotif() {
        enAttente();
        assertThrows(BusinessException.class, () -> service.rejeter(acquisitionId, " ", rp));
        assertEquals(StatutAcquisition.REJETEE, service.rejeter(acquisitionId, "Budget épuisé", rp).statut());
    }

    @Test
    void leBonDeCommandeNeSEtablitQueSurUneAcquisitionApprouvee() {
        enAttente();
        assertThrows(BusinessException.class, () -> service.etablirBonCommande(acquisitionId, bon(), comptable));
    }

    @Test
    void leComptableEtablitLeBonApresApprobation() {
        Acquisition a = enAttente();
        a.setStatut(StatutAcquisition.APPROUVEE);
        AcquisitionResponse r = service.etablirBonCommande(acquisitionId, bon(), comptable);
        assertEquals(StatutAcquisition.BON_COMMANDE, r.statut());
        assertEquals("BC-2026-014", r.bonNumero());
        assertEquals("Fournisseur Dakar", r.bonFournisseur());
    }

    @Test
    void laVerificationDuRafEtDuDirecteurConformeLAchat() {
        Acquisition a = enAttente();
        a.setStatut(StatutAcquisition.BON_COMMANDE);
        AcquisitionResponse premiere = service.conformeParRaf(acquisitionId, raf);
        assertEquals(StatutAcquisition.BON_COMMANDE, premiere.statut());
        AcquisitionResponse seconde = service.conformeParDe(acquisitionId, directeur);
        assertEquals(StatutAcquisition.CONFORME, seconde.statut());
    }

    @Test
    void leRejetDuBonExigeQueLeBonSoitEtabli() {
        Acquisition a = enAttente();
        a.setStatut(StatutAcquisition.APPROUVEE);
        assertThrows(BusinessException.class, () -> service.rejeterBon(acquisitionId, "Non conforme", directeur));
        a.setStatut(StatutAcquisition.BON_COMMANDE);
        assertEquals(StatutAcquisition.REJETEE, service.rejeterBon(acquisitionId, "Non conforme", directeur).statut());
    }

    private BonCommandeRequest bon() {
        return new BonCommandeRequest("BC-2026-014", "Fournisseur Dakar", new BigDecimal("450000"),
                LocalDate.of(2026, 12, 3));
    }
}
