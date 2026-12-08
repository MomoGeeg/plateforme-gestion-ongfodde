package ong.fodde.modules.financier.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.multipart.MultipartFile;

import ong.fodde.modules.auth.entity.Role;
import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.auth.repository.UserRepository;
import ong.fodde.modules.circuits.entity.TypeCircuit;
import ong.fodde.modules.circuits.service.MoteurEnMemoire;
import ong.fodde.modules.financier.entity.Avance;
import ong.fodde.modules.financier.entity.JustificationAvance;
import ong.fodde.modules.financier.entity.StatutAvance;
import ong.fodde.modules.financier.entity.StatutJustification;
import ong.fodde.modules.financier.repository.AvanceRepository;
import ong.fodde.modules.financier.repository.JustificationAvanceRepository;
import ong.fodde.modules.financier.repository.PieceJustificationRepository;
import ong.fodde.modules.ged.service.StockageFichierService;
import ong.fodde.modules.projets.repository.ActiviteRepository;
import ong.fodde.modules.projets.repository.ProjetRepository;
import ong.fodde.shared.exception.BusinessException;

/** Justificatifs d'avance par le circuit JUSTIFICATIF : dépôt, validation RAF, imputation, renvoi, étape sautée. */
class CircuitJustificationTest {

    private final MoteurEnMemoire moteur = new MoteurEnMemoire();
    private final AvanceRepository avances = mock(AvanceRepository.class);
    private final JustificationAvanceRepository justifications = mock(JustificationAvanceRepository.class);
    private final List<JustificationAvance> base = new ArrayList<>();
    private final AvanceService avanceService = new AvanceService(avances, mock(UserRepository.class), mock(ProjetRepository.class));
    private final JustificationAvanceService service;

    private final User animateur = compte("ROLE_ANIMATEUR");
    private final User raf = compte("ROLE_RAF");
    private final User de = compte("ROLE_SE");
    private final Avance avance = new Avance();

    CircuitJustificationTest() {
        moteur.etape(TypeCircuit.JUSTIFICATIF, 1, "ROLE_RAF", "Validation du RAF");
        service = new JustificationAvanceService(justifications, mock(PieceJustificationRepository.class), avances,
                avanceService, mock(UserRepository.class), moteur.service, mock(StockageFichierService.class),
                mock(ActiviteRepository.class), mock(ProjetRepository.class));
        avance.setId(UUID.randomUUID());
        avance.setBeneficiaireId(animateur.getId());
        avance.setMontant(new BigDecimal("450000"));
        avance.setStatut(StatutAvance.EN_COURS);
        when(avances.findById(avance.getId())).thenReturn(Optional.of(avance));
        when(avances.save(any(Avance.class))).thenAnswer(i -> i.getArgument(0));
        when(justifications.save(any(JustificationAvance.class))).thenAnswer(i -> {
            JustificationAvance j = i.getArgument(0);
            if (j.getId() == null) {
                j.setId(UUID.randomUUID());
                base.add(j);
                when(justifications.findById(j.getId())).thenReturn(Optional.of(j));
            }
            return j;
        });
        when(justifications.findByAvanceIdAndIsDeletedFalseOrderByCreatedAtAsc(any())).thenAnswer(i -> List.copyOf(base));
    }

    private static User compte(String role) {
        User u = new User();
        u.setId(UUID.randomUUID());
        Role r = new Role();
        r.setNom(role);
        u.setRoles(Set.of(r));
        return u;
    }

    private static List<MultipartFile> piece() {
        return List.of(new MockMultipartFile("fichiers", "facture.pdf", "application/pdf", new byte[] {1, 2, 3}));
    }

    private UUID deposer(User qui, String montant) {
        return service.soumettre(avance.getId(), new BigDecimal(montant), LocalDate.of(2026, 12, 5), null, piece(), qui).id();
    }

    @Test
    void depotPuisValidationRafImputeLeMontant() {
        UUID id = deposer(animateur, "300000");
        assertThrows(AccessDeniedException.class, () -> service.valider(id, animateur), "pas sa propre demande");
        service.valider(id, raf);
        assertEquals(StatutJustification.VALIDEE, service.lister(avance.getId(), raf).get(0).statut());
        assertEquals(0, new BigDecimal("300000").compareTo(avance.getMontantJustifie()));
        assertEquals(StatutAvance.PARTIELLEMENT_JUSTIFIEE, avance.getStatut());

        UUID reste = deposer(animateur, "150000");
        service.valider(reste, raf);
        assertEquals(StatutAvance.SOLDEE, avance.getStatut());
    }

    @Test
    void renvoiAvecMotifNImputeRien() {
        UUID id = deposer(animateur, "100000");
        assertThrows(BusinessException.class, () -> service.renvoyer(id, " ", raf));
        service.renvoyer(id, "Facture illisible", raf);
        assertEquals(StatutJustification.RENVOYEE, base.get(0).getStatut());
        assertEquals(0, BigDecimal.ZERO.compareTo(avance.getMontantJustifie()));
        assertTrue(moteur.service.enAttente(TypeCircuit.JUSTIFICATIF, id).isEmpty());
    }

    @Test
    void montantAuDelaDuResteEtSansPieceRefuses() {
        deposer(animateur, "400000");
        assertThrows(BusinessException.class, () -> deposer(animateur, "60000"), "400 000 déjà en attente");
        assertThrows(BusinessException.class, () -> service.soumettre(avance.getId(), new BigDecimal("1000"),
                null, null, List.of(), animateur));
    }

    @Test
    void unAutreQueLeBeneficiaireNeDeposePas() {
        User autre = compte("ROLE_TECHNICIEN_TERRAIN");
        assertThrows(AccessDeniedException.class, () -> deposer(autre, "1000"));
    }

    @Test
    void leJustificatifDeLaRafVaAuDirecteur() {
        avance.setBeneficiaireId(raf.getId());
        UUID id = deposer(raf, "50000");
        assertThrows(AccessDeniedException.class, () -> service.valider(id, raf));
        service.valider(id, de);
        assertEquals(StatutJustification.VALIDEE, base.get(0).getStatut());
    }
}
