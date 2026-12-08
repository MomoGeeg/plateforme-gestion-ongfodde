package ong.fodde.modules.financier.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ong.fodde.modules.auth.repository.UserRepository;
import ong.fodde.modules.financier.dto.AvanceRequest;
import ong.fodde.modules.financier.dto.AvanceResponse;
import ong.fodde.modules.financier.entity.Avance;
import ong.fodde.modules.financier.entity.StatutAvance;
import ong.fodde.modules.financier.repository.AvanceRepository;
import ong.fodde.modules.projets.repository.ProjetRepository;
import ong.fodde.shared.exception.ResourceNotFoundException;

import static ong.fodde.shared.util.Prechargement.precharger;

@Service
@Transactional
public class AvanceService {

    private final AvanceRepository avanceRepository;
    private final UserRepository userRepository;
    private final ProjetRepository projetRepository;

    public AvanceService(AvanceRepository avanceRepository,
                         UserRepository userRepository,
                         ProjetRepository projetRepository) {
        this.avanceRepository = avanceRepository;
        this.userRepository = userRepository;
        this.projetRepository = projetRepository;
    }

    public AvanceResponse creerAvance(AvanceRequest request) {
        Avance avance = new Avance();
        avance.setBeneficiaireId(request.beneficiaireId());
        avance.setProjetId(request.projetId());
        avance.setMontant(request.montant());
        avance.setMotif(request.motif());
        avance.setDateOctroi(request.dateOctroi() != null ? request.dateOctroi() : LocalDate.now());
        avance.setStatut(StatutAvance.EN_COURS);

        Avance saved = avanceRepository.save(avance);
        return toResponse(saved);
    }

    /** Avance née du déblocage des fonds d'une sous-activité validée (une au plus par sous-activité). */
    public Avance creerPourSousActivite(UUID sousActiviteId, UUID beneficiaireId, UUID projetId, BigDecimal montant,
                                        String motif, UUID auteur) {
        if (avanceRepository.findFirstBySousActiviteId(sousActiviteId).isPresent()) {
            throw new ong.fodde.shared.exception.BusinessException("Les fonds de cette sous-activité sont déjà débloqués");
        }
        Avance avance = new Avance();
        avance.setBeneficiaireId(beneficiaireId);
        avance.setProjetId(projetId);
        avance.setMontant(montant);
        avance.setMotif(motif);
        avance.setDateOctroi(LocalDate.now());
        avance.setStatut(StatutAvance.EN_COURS);
        avance.setSousActiviteId(sousActiviteId);
        avance.setCreatedBy(auteur);
        return avanceRepository.save(avance);
    }

    /** Impute un justificatif validé : l'avance est soldée quand les justificatifs couvrent son montant. */
    public void imputerJustification(UUID avanceId, BigDecimal montant, LocalDate date) {
        Avance avance = avanceRepository.findById(avanceId)
                .orElseThrow(() -> new ResourceNotFoundException("Avance non trouvée avec l'id : " + avanceId));
        BigDecimal justifie = (avance.getMontantJustifie() == null ? BigDecimal.ZERO : avance.getMontantJustifie()).add(montant);
        avance.setMontantJustifie(justifie);
        avance.setDateJustification(date);
        avance.setStatut(justifie.compareTo(avance.getMontant()) >= 0 ? StatutAvance.SOLDEE : StatutAvance.PARTIELLEMENT_JUSTIFIEE);
        avanceRepository.save(avance);
    }

    @Transactional(readOnly = true)
    public List<AvanceResponse> listerAvancesProjet(UUID projetId) {
        return toResponses(avanceRepository.findByProjetId(projetId));
    }

    @Transactional(readOnly = true)
    public List<AvanceResponse> listerAvancesBeneficiaire(UUID beneficiaireId) {
        return toResponses(avanceRepository.findByBeneficiaireId(beneficiaireId));
    }

    /** Liste toutes les avances. Si justifiee=false → exclut les SOLDEE. */
    @Transactional(readOnly = true)
    public List<AvanceResponse> listerToutesAvances(Boolean justifiee) {
        return toResponses(avanceRepository.findAll().stream()
                .filter(a -> justifiee == null || Boolean.TRUE.equals(justifiee)
                        ? true
                        : a.getStatut() != StatutAvance.SOLDEE)
                .toList());
    }

    /** Conversion d'une liste : bénéficiaires et projets chargés en une requête chacun. */
    private List<AvanceResponse> toResponses(List<Avance> avances) {
        precharger(userRepository, avances, Avance::getBeneficiaireId);
        precharger(projetRepository, avances, Avance::getProjetId);
        return avances.stream().map(this::toResponse).toList();
    }

    public AvanceResponse justifierAvance(UUID id, BigDecimal montantJustifie, LocalDate dateJustification) {
        Avance avance = avanceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Avance non trouvée avec l'id : " + id));

        avance.setMontantJustifie(montantJustifie);
        avance.setDateJustification(dateJustification != null ? dateJustification : LocalDate.now());

        if (montantJustifie.compareTo(avance.getMontant()) >= 0) {
            avance.setStatut(StatutAvance.SOLDEE);
        } else {
            avance.setStatut(StatutAvance.PARTIELLEMENT_JUSTIFIEE);
        }

        Avance saved = avanceRepository.save(avance);
        return toResponse(saved);
    }

    private AvanceResponse toResponse(Avance a) {
        String beneficiaireNom = userRepository.findById(a.getBeneficiaireId())
                .map(u -> u.getPrenom() + " " + u.getNom())
                .orElse(null);

        String projetCode = projetRepository.findById(a.getProjetId())
                .map(p -> p.getCode())
                .orElse(null);

        long joursEcoules = a.getDateOctroi() != null
                ? ChronoUnit.DAYS.between(a.getDateOctroi(), LocalDate.now())
                : 0;

        return new AvanceResponse(
                a.getId(),
                a.getBeneficiaireId(),
                beneficiaireNom,
                a.getProjetId(),
                projetCode,
                a.getMontant(),
                a.getMotif(),
                a.getStatut(),
                a.getDateOctroi(),
                a.getDateJustification(),
                a.getMontantJustifie(),
                joursEcoules,
                a.getCreatedAt()
        );
    }
}
