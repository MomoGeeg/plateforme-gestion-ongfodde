package ong.fodde.modules.projets.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.projets.dto.DemandeBudgetResponse;
import ong.fodde.modules.projets.dto.RepartitionBudget;
import ong.fodde.modules.projets.entity.DemandeBudget;
import ong.fodde.modules.projets.entity.Projet;
import ong.fodde.modules.projets.entity.StatutDemandeBudget;
import ong.fodde.modules.projets.repository.DemandeBudgetRepository;
import ong.fodde.modules.projets.repository.ProjetRepository;
import ong.fodde.shared.exception.BusinessException;
import ong.fodde.shared.exception.ResourceNotFoundException;

/**
 * Modification du budget d'un projet validé : le RP la demande, le RAF la valide, puis le
 * Directeur exécutif. Elle n'est appliquée au projet qu'à la dernière validation.
 */
@Service
public class DemandeBudgetService {

    private final DemandeBudgetRepository demandes;
    private final ProjetRepository projets;
    private final ProjetService projetService;
    private final DroitsProjet droits;

    public DemandeBudgetService(DemandeBudgetRepository demandes, ProjetRepository projets,
                                ProjetService projetService, DroitsProjet droits) {
        this.demandes = demandes;
        this.projets = projets;
        this.projetService = projetService;
        this.droits = droits;
    }

    @Transactional
    public DemandeBudgetResponse demander(UUID projetId, RepartitionBudget r, User user) {
        if (!droits.aUnRole(user, "ROLE_RESPONSABLE_PROGRAMMES", "ROLE_ADMIN")) {
            throw new AccessDeniedException("Seul le responsable des programmes demande une modification du budget");
        }
        Projet projet = projet(projetId);
        if (!ProjetService.STATUTS_BUDGET_VALIDE.contains(projet.getStatut())) {
            throw new BusinessException("Le budget d'un projet non validé se modifie directement");
        }
        if (r == null) {
            throw new BusinessException("Indiquez la répartition du budget");
        }
        projetService.controlerRepartition(projet, r);

        DemandeBudget d = new DemandeBudget();
        d.setProjetId(projetId);
        d.setBudgetSalaires(montant(r.salaires()));
        d.setBudgetActivites(montant(r.activites()));
        d.setBudgetAchats(montant(r.achats()));
        d.setBudgetCarburant(montant(r.carburant()));
        d.setStatut(StatutDemandeBudget.EN_ATTENTE_RAF);
        d.setDemandeParId(user.getId());
        return toResponse(demandes.save(d));
    }

    @Transactional(readOnly = true)
    public List<DemandeBudgetResponse> lister(UUID projetId) {
        return demandes.findByProjetIdOrderByCreatedAtDesc(projetId).stream().map(this::toResponse).toList();
    }

    @Transactional
    public DemandeBudgetResponse validerRaf(UUID id, User user) {
        if (!droits.aUnRole(user, "ROLE_RAF", "ROLE_ADMIN")) {
            throw new AccessDeniedException("Seul le RAF valide la première étape d'une demande de budget");
        }
        DemandeBudget d = demande(id);
        exigerStatut(d, StatutDemandeBudget.EN_ATTENTE_RAF);
        d.setValideRafParId(user.getId());
        d.setValideRafAt(LocalDateTime.now());
        d.setStatut(StatutDemandeBudget.EN_ATTENTE_SE);
        return toResponse(demandes.save(d));
    }

    /** Dernière étape : la répartition demandée est appliquée au projet. */
    @Transactional
    public DemandeBudgetResponse validerSe(UUID id, User user) {
        if (!droits.aUnRole(user, "ROLE_SE", "ROLE_ADMIN")) {
            throw new AccessDeniedException("Seul le Directeur exécutif valide la dernière étape d'une demande de budget");
        }
        DemandeBudget d = demande(id);
        exigerStatut(d, StatutDemandeBudget.EN_ATTENTE_SE);
        Projet projet = projet(d.getProjetId());
        if (!ProjetService.STATUTS_BUDGET_VALIDE.contains(projet.getStatut())) {
            throw new BusinessException("Le projet n'est plus validé : la demande ne peut pas être appliquée");
        }
        projetService.appliquerRepartition(projet, versRepartition(d));
        projets.save(projet);
        d.setValideSeParId(user.getId());
        d.setValideSeAt(LocalDateTime.now());
        d.setStatut(StatutDemandeBudget.VALIDEE);
        return toResponse(demandes.save(d));
    }

    /** Rejet par le RAF (première étape) ou le Directeur exécutif (dernière étape), avec motif. */
    @Transactional
    public DemandeBudgetResponse rejeter(UUID id, String motif, User user) {
        DemandeBudget d = demande(id);
        if (d.getStatut() == StatutDemandeBudget.EN_ATTENTE_RAF) {
            if (!droits.aUnRole(user, "ROLE_RAF", "ROLE_ADMIN")) {
                throw new AccessDeniedException("Seul le RAF rejette cette demande");
            }
        } else if (d.getStatut() == StatutDemandeBudget.EN_ATTENTE_SE) {
            if (!droits.aUnRole(user, "ROLE_SE", "ROLE_ADMIN")) {
                throw new AccessDeniedException("Seul le Directeur exécutif rejette cette demande");
            }
        } else {
            throw new BusinessException("Cette demande n'est plus en attente de validation");
        }
        if (motif == null || motif.isBlank()) {
            throw new BusinessException("Indiquez le motif du rejet");
        }
        d.setMotifRejet(motif.trim());
        d.setStatut(StatutDemandeBudget.REJETEE);
        return toResponse(demandes.save(d));
    }

    private Projet projet(UUID id) {
        return projets.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Projet introuvable : " + id));
    }

    private DemandeBudget demande(UUID id) {
        return demandes.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Demande de budget introuvable : " + id));
    }

    private void exigerStatut(DemandeBudget d, StatutDemandeBudget attendu) {
        if (d.getStatut() != attendu) {
            throw new BusinessException("Cette demande n'est pas à l'étape attendue (" + d.getStatut() + ")");
        }
    }

    private static BigDecimal montant(BigDecimal m) {
        return m == null ? BigDecimal.ZERO : m;
    }

    private static RepartitionBudget versRepartition(DemandeBudget d) {
        return new RepartitionBudget(d.getBudgetSalaires(), d.getBudgetActivites(), d.getBudgetAchats(),
                d.getBudgetCarburant());
    }

    private DemandeBudgetResponse toResponse(DemandeBudget d) {
        return new DemandeBudgetResponse(d.getId(), d.getProjetId(), versRepartition(d), d.getStatut(),
                d.getMotifRejet(), d.getDemandeParId(), d.getValideRafParId(), d.getValideRafAt(),
                d.getValideSeParId(), d.getValideSeAt(), d.getCreatedAt());
    }
}
