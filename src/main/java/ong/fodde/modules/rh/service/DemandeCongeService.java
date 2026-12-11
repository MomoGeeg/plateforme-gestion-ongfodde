package ong.fodde.modules.rh.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.auth.repository.UserRepository;
import ong.fodde.modules.circuits.dto.CircuitDtos.LigneAValider;
import ong.fodde.modules.circuits.entity.StatutEtape;
import ong.fodde.modules.circuits.entity.TypeCircuit;
import ong.fodde.modules.circuits.service.CircuitValidationService;
import ong.fodde.modules.circuits.service.CircuitValidationService.Avancement;
import ong.fodde.modules.historique.dto.EtapeHistorique;
import ong.fodde.modules.historique.entity.TypeDemande;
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
import ong.fodde.shared.exception.ResourceNotFoundException;

/**
 * Demandes de congé, branchées sur le moteur de circuits (circuit CONGE, 09/12/2026) : la demande
 * (EN_ATTENTE) attend la RAF ; un congé de la RAF part au DE (repli, personne ne valide sa propre
 * demande). Validée, elle passe APPROUVE ; refusée, REJETE avec motif. Les jours sont des jours ouvrés.
 * Le demandeur, pour le moteur, est le compte de l'employé concerné, même quand la RAF saisit le congé.
 * VALIDE_RH n'est plus produit (ancienne étape RH, la RAF fait la RH).
 */
@Service
@Transactional
public class DemandeCongeService {

    private final DemandeCongeRepository demandeCongeRepository;
    private final EmployeRepository employeRepository;
    private final HistoriqueService historiqueService;
    private final CircuitValidationService circuits;
    private final CalendrierConges calendrier;
    private final UserRepository userRepository;

    /** Clôture des présences : facultatif pour les tests qui construisent le service à la main. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private VerrouPresences verrouPresences;

    public DemandeCongeService(DemandeCongeRepository demandeCongeRepository,
                               EmployeRepository employeRepository,
                               HistoriqueService historiqueService,
                               CircuitValidationService circuits,
                               CalendrierConges calendrier,
                               UserRepository userRepository) {
        this.demandeCongeRepository = demandeCongeRepository;
        this.employeRepository = employeRepository;
        this.historiqueService = historiqueService;
        this.circuits = circuits;
        this.calendrier = calendrier;
        this.userRepository = userRepository;
    }

    private static boolean aUnRole(User user, String... roles) {
        return user.getRoles().stream().anyMatch(r -> List.of(roles).contains(r.getNom()));
    }

    /** Employé concerné par la demande (le contrôle d'accès se fait dans le contrôleur). */
    @Transactional(readOnly = true)
    public UUID employeDeLaDemande(UUID id) {
        return getOrThrow(id).getEmployeId();
    }

    /** Historique de la demande de congé : demande, validation des RH, décision du RAF ou annulation. */
    @Transactional(readOnly = true)
    public List<EtapeHistorique> historique(UUID id) {
        DemandeConge d = getOrThrow(id);
        // Demandes traitées avant l'historique : l'approbation (qui, quand) est connue ; le rejet, sans auteur.
        List<EtapeHistorique> anciennes = switch (d.getStatut()) {
            case APPROUVE -> List.of(historiqueService.reconstituer(StatutConge.EN_ATTENTE, StatutConge.APPROUVE,
                    d.getValideParRaf(), null, d.getDateValidationRaf()));
            case EN_ATTENTE, VALIDE_RH -> List.of();
            default -> List.of(historiqueService.reconstituer(StatutConge.EN_ATTENTE, d.getStatut(),
                    null, d.getMotifRejet(), null));
        };
        EtapeHistorique creation = historiqueService.reconstituer(null, StatutConge.EN_ATTENTE, null, null, d.getCreatedAt());
        return historiqueService.historique(TypeDemande.CONGE, id, creation, anciennes);
    }

    private DemandeConge getOrThrow(UUID id) {
        return demandeCongeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Demande de congé non trouvée avec l'id : " + id));
    }

    /**
     * Nouvelle demande. Sans employé indiqué (ou pour soi-même), la personne connectée demande
     * pour elle. La RAF (ou les RH, l'admin) peut saisir un congé pour un employé. Dans tous les cas
     * la demande attend la décision prévue par le circuit CONGE.
     */
    public DemandeCongeResponse soumettreDemande(DemandeCongeRequest request, User auteur) {
        Employe moi = employeRepository.findByUserId(auteur.getId()).orElse(null);
        boolean pourUnAutre = request.employeId() != null
                && (moi == null || !moi.getId().equals(request.employeId()));

        Employe employe;
        if (pourUnAutre) {
            if (!aUnRole(auteur, "ROLE_RH", "ROLE_RAF", "ROLE_ADMIN")) {
                throw new AccessDeniedException("Seuls les RH enregistrent un congé pour un autre employé");
            }
            employe = employeRepository.findById(request.employeId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Employé non trouvé avec l'id : " + request.employeId()));
        } else if (moi != null) {
            employe = moi;
        } else {
            throw new BusinessException("Votre compte n'est lié à aucune fiche employé : adressez-vous aux RH.");
        }

        if (request.dateFin().isBefore(request.dateDebut())) {
            throw new BusinessException("La date de fin est avant la date de début");
        }
        if (verrouPresences != null) {
            verrouPresences.verifierOuvert(request.dateDebut(), request.dateFin(), "enregistrement d'un congé");
        }
        int nbJours = calendrier.joursOuvres(request.dateDebut(), request.dateFin());
        if (nbJours == 0) {
            throw new BusinessException("La période ne compte aucun jour ouvré");
        }

        DemandeConge demande = new DemandeConge();
        demande.setEmployeId(employe.getId());
        demande.setTypeConge(request.typeConge());
        demande.setDateDebut(request.dateDebut());
        demande.setDateFin(request.dateFin());
        demande.setMotif(request.motif());
        demande.setJustificatifUrl(request.justificatifUrl());
        demande.setNbJours(nbJours);
        demande.setStatut(StatutConge.EN_ATTENTE);

        DemandeConge saved = demandeCongeRepository.save(demande);
        circuits.ouvrir(TypeCircuit.CONGE, saved.getId(), demandeurPourLeCircuit(employe), "DEMANDE");
        historiqueService.enregistrer(TypeDemande.CONGE, saved.getId(), null, saved.getStatut(), auteur.getId(), null);
        return toResponse(saved);
    }

    /** Compte de l'employé concerné ; sans compte, un demandeur sans rôle (aucune étape sautée). */
    private User demandeurPourLeCircuit(Employe employe) {
        if (employe.getUserId() != null) {
            Optional<User> compte = userRepository.findById(employe.getUserId());
            if (compte.isPresent()) {
                return compte.get();
            }
        }
        User anonyme = new User();
        anonyme.setRoles(Set.of());
        return anonyme;
    }

    /** Circuit d'une demande soumise avant le branchement du moteur : ouvert à la première décision. */
    private void assurerCircuit(DemandeConge d) {
        if (!circuits.etapes(TypeCircuit.CONGE, d.getId()).isEmpty()) {
            return;
        }
        Employe employe = employeRepository.findById(d.getEmployeId())
                .orElseThrow(() -> new ResourceNotFoundException("Employé non trouvé avec l'id : " + d.getEmployeId()));
        circuits.ouvrir(TypeCircuit.CONGE, d.getId(), demandeurPourLeCircuit(employe), "DEMANDE");
    }

    private static boolean enCours(StatutConge s) {
        return s == StatutConge.EN_ATTENTE || s == StatutConge.VALIDE_RH;
    }

    /**
     * Valide l'étape qui attend l'utilisateur (moteur). Circuit terminé : le congé est approuvé
     * (l'ancien compteur employes.solde_conges est encore débité pour la page « Mes congés »).
     */
    public DemandeCongeResponse valider(UUID id, User user) {
        DemandeConge demande = getOrThrow(id);
        if (!enCours(demande.getStatut())) {
            throw new BusinessException("Cette demande n'attend plus de décision");
        }
        if (verrouPresences != null) {
            verrouPresences.verifierOuvert(demande.getDateDebut(), demande.getDateFin(), "validation d'un congé");
        }
        assurerCircuit(demande);
        Avancement avancement = circuits.valider(TypeCircuit.CONGE, id, user, null);
        if (!avancement.terminee()) {
            return toResponse(demande);
        }
        StatutConge avant = demande.getStatut();
        demande.setStatut(StatutConge.APPROUVE);
        demande.setValideParRaf(user.getId());
        demande.setDateValidationRaf(LocalDateTime.now());
        if (demande.getTypeConge() == TypeConge.ANNUEL && demande.getNbJours() != null) {
            employeRepository.findById(demande.getEmployeId()).ifPresent(employe -> {
                int solde = employe.getSoldeConges() != null ? employe.getSoldeConges() : 0;
                employe.setSoldeConges(solde - demande.getNbJours());
                employeRepository.save(employe);
            });
        }
        demandeCongeRepository.save(demande);
        historiqueService.enregistrer(TypeDemande.CONGE, id, avant, StatutConge.APPROUVE, user.getId(), null);
        return toResponse(demande);
    }

    /** Ligne de la page « À valider » (moteur). */
    @Transactional(readOnly = true)
    public Optional<LigneAValider> ligneAValider(UUID id) {
        return demandeCongeRepository.findById(id).map(d -> {
            Employe e = employeRepository.findById(d.getEmployeId()).orElse(null);
            String nom = e == null ? null : (e.getPrenom() + " " + e.getNom()).trim();
            String objet = "Congé " + libelle(d.getTypeConge()) + " du " + d.getDateDebut() + " au " + d.getDateFin();
            return new LigneAValider(null, objet, nom, null, null, d.getNbJours(), d.getCreatedAt());
        });
    }

    static String libelle(TypeConge t) {
        return switch (t) {
            case ANNUEL -> "annuel";
            case MALADIE -> "maladie";
            case MATERNITE -> "maternité";
            case PATERNITE -> "paternité";
            case EXCEPTIONNEL -> "exceptionnel";
            case SANS_SOLDE -> "sans solde";
            case RECUPERATION -> "récupération";
            case MISSION -> "mission";
        };
    }

    /** Rejet, motif obligatoire, par la personne qu'attend l'étape du circuit. */
    public DemandeCongeResponse rejeter(UUID id, User auteur, String motif) {
        DemandeConge demande = getOrThrow(id);
        StatutConge avant = demande.getStatut();
        if (!enCours(avant)) {
            throw new BusinessException("Cette demande n'attend plus de décision");
        }
        if (motif == null || motif.isBlank()) {
            throw new BusinessException("Indiquez le motif du refus");
        }
        assurerCircuit(demande);
        circuits.rejeter(TypeCircuit.CONGE, id, auteur, motif.trim());
        demande.setStatut(StatutConge.REJETE);
        demande.setMotifRejet(motif.trim());
        demandeCongeRepository.save(demande);
        historiqueService.enregistrer(TypeDemande.CONGE, id, avant, StatutConge.REJETE, auteur.getId(), motif.trim());
        return toResponse(demande);
    }

    /** Annulation par l'employé lui-même ou par les RH, tant que le RAF n'a pas décidé. */
    public DemandeCongeResponse annuler(UUID id, User auteur) {
        DemandeConge demande = getOrThrow(id);
        StatutConge avant = demande.getStatut();
        if (avant != StatutConge.EN_ATTENTE && avant != StatutConge.VALIDE_RH) {
            throw new BusinessException("Seules les demandes en cours de validation peuvent être annulées");
        }
        boolean luiMeme = employeRepository.findByUserId(auteur.getId())
                .map(e -> e.getId().equals(demande.getEmployeId()))
                .orElse(false);
        if (!luiMeme && !aUnRole(auteur, "ROLE_RH", "ROLE_RAF", "ROLE_ADMIN")) {
            throw new AccessDeniedException("Seuls l'employé concerné ou les RH peuvent annuler cette demande");
        }

        demande.setStatut(StatutConge.ANNULE);
        demandeCongeRepository.save(demande);
        circuits.reporter(TypeCircuit.CONGE, id, auteur.getId(), null, StatutEtape.ANNULEE, "Demande annulée");
        historiqueService.enregistrer(TypeDemande.CONGE, id, avant, StatutConge.ANNULE, auteur.getId(), null);
        return toResponse(demande);
    }

    @Transactional(readOnly = true)
    public List<DemandeCongeResponse> mesConges(UUID employeId) {
        return demandeCongeRepository.findByEmployeId(employeId).stream()
                .map(this::toResponse)
                .toList();
    }

    /** Congés de la personne dont la fiche employé est liée à ce compte ; liste vide sinon. */
    @Transactional(readOnly = true)
    public List<DemandeCongeResponse> mesCongesUtilisateur(UUID userId) {
        return employeRepository.findByUserId(userId)
                .map(e -> mesConges(e.getId()))
                .orElse(List.of());
    }

    @Transactional(readOnly = true)
    public List<DemandeCongeResponse> listerTous() {
        return demandeCongeRepository.findAll().stream()
                .map(this::toResponse)
                .toList();
    }

    /** Demandes en cours de validation : chez les RH ou chez le RAF. */
    @Transactional(readOnly = true)
    public List<DemandeCongeResponse> congesEnAttente() {
        return Stream.concat(
                        demandeCongeRepository.findByStatut(StatutConge.EN_ATTENTE).stream(),
                        demandeCongeRepository.findByStatut(StatutConge.VALIDE_RH).stream())
                .map(this::toResponse)
                .toList();
    }

    private DemandeCongeResponse toResponse(DemandeConge d) {
        return new DemandeCongeResponse(
                d.getId(),
                d.getEmployeId(),
                d.getTypeConge(),
                d.getDateDebut(),
                d.getDateFin(),
                d.getMotif(),
                d.getStatut(),
                d.getValideParRaf(),
                d.getDateValidationRaf(),
                d.getJustificatifUrl(),
                d.getMotifRejet(),
                d.getNbJours(),
                d.getCreatedAt(),
                d.getValideParRh(),
                d.getDateValidationRh()
        );
    }
}
