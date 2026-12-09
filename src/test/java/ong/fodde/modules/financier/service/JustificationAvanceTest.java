package ong.fodde.modules.financier.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
import ong.fodde.modules.financier.entity.Avance;
import ong.fodde.modules.financier.entity.JustificationAvance;
import ong.fodde.modules.financier.entity.StatutAvance;
import ong.fodde.modules.financier.entity.StatutJustification;
import ong.fodde.modules.financier.repository.AvanceRepository;
import ong.fodde.modules.financier.repository.JustificationAvanceRepository;
import ong.fodde.modules.financier.repository.PieceJustificationRepository;
import ong.fodde.modules.ged.service.StockageFichierService;
import ong.fodde.modules.projets.repository.ProjetRepository;
import ong.fodde.shared.exception.BusinessException;

/** Justificatifs d'avance : un justificatif ne se valide pas, il est imputé dès son dépôt avec ses pièces. */
class JustificationAvanceTest {

    private final AvanceRepository avances = mock(AvanceRepository.class);
    private final JustificationAvanceRepository justifications = mock(JustificationAvanceRepository.class);
    private final List<JustificationAvance> base = new ArrayList<>();
    private final AvanceService avanceService = new AvanceService(avances, mock(UserRepository.class), mock(ProjetRepository.class));
    private final JustificationAvanceService service;

    private final User animateur = compte("ROLE_ANIMATEUR");
    private final User comptable = compte("ROLE_COMPTABLE");
    private final Avance avance = new Avance();

    JustificationAvanceTest() {
        service = new JustificationAvanceService(justifications, mock(PieceJustificationRepository.class), avances,
                avanceService, mock(StockageFichierService.class));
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

    private void deposer(User qui, String montant) {
        service.soumettre(avance.getId(), new BigDecimal(montant), LocalDate.of(2026, 12, 5), null, piece(), qui);
    }

    @Test
    void leDepotImputeAussitotLeMontant() {
        deposer(animateur, "300000");
        assertEquals(StatutJustification.VALIDEE, base.get(0).getStatut());
        assertEquals(0, new BigDecimal("300000").compareTo(avance.getMontantJustifie()));
        assertEquals(StatutAvance.PARTIELLEMENT_JUSTIFIEE, avance.getStatut());
        deposer(comptable, "150000");
        assertEquals(StatutAvance.SOLDEE, avance.getStatut());
    }

    @Test
    void montantAuDelaDuResteEtSansPieceRefuses() {
        deposer(animateur, "400000");
        assertThrows(BusinessException.class, () -> deposer(animateur, "60000"), "reste 50 000");
        assertThrows(BusinessException.class, () -> service.soumettre(avance.getId(), new BigDecimal("1000"),
                null, null, List.of(), animateur));
    }

    @Test
    void uneAvanceSoldeeNeSeJustifiePlus() {
        deposer(animateur, "450000");
        assertThrows(BusinessException.class, () -> deposer(animateur, "1"));
    }

    @Test
    void unAutreQueLeBeneficiaireNeDeposePas() {
        User autre = compte("ROLE_TECHNICIEN_TERRAIN");
        assertThrows(AccessDeniedException.class, () -> deposer(autre, "1000"));
    }
}
