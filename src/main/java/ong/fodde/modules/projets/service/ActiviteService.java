package ong.fodde.modules.projets.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.circuits.entity.TypeCircuit;
import ong.fodde.modules.circuits.service.CircuitValidationService;
import ong.fodde.modules.auth.repository.UserRepository;
import ong.fodde.modules.projets.dto.ActiviteRequest;
import ong.fodde.modules.projets.dto.ActiviteResponse;
import ong.fodde.modules.projets.entity.Activite;
import ong.fodde.modules.projets.entity.Perimetre;
import ong.fodde.modules.projets.entity.Projet;
import ong.fodde.modules.projets.entity.StatutActivite;
import ong.fodde.modules.projets.entity.StatutProjet;
import ong.fodde.modules.projets.entity.StatutValidationActivite;
import ong.fodde.modules.projets.entity.TypeActivite;
import ong.fodde.modules.projets.entity.TypePiece;
import ong.fodde.modules.projets.repository.ActiviteRepository;
import ong.fodde.modules.projets.repository.AnimateurProjetRepository;
import ong.fodde.modules.projets.repository.PieceActiviteRepository;
import ong.fodde.modules.projets.repository.PerimetreRepository;
import ong.fodde.modules.projets.repository.ProjetRepository;
import ong.fodde.modules.projets.repository.ResultatAttenduRepository;
import ong.fodde.shared.exception.BusinessException;
import ong.fodde.shared.exception.ResourceNotFoundException;

/**
 * Activités d'un projet. Au montage (brouillon), le RP et le chef de projet les planifient sous
 * les résultats attendus ; un projet actif peut encore en recevoir. L'exécution (démarrage,
 * avancement) viendra avec la phase suivante.
 */
@Service
@Transactional
public class ActiviteService {

    private final ActiviteRepository activiteRepository;
    private final ProjetRepository projetRepository;
    private final ResultatAttenduRepository resultatRepository;
    private final UserRepository userRepository;
    private final PerimetreRepository perimetreRepository;
    private final AnimateurProjetRepository animateurRepository;
    private final PieceActiviteRepository pieceRepository;
    private final DroitsProjet droits;

    public ActiviteService(ActiviteRepository activiteRepository, ProjetRepository projetRepository,
                           ResultatAttenduRepository resultatRepository, UserRepository userRepository,
                           PerimetreRepository perimetreRepository, AnimateurProjetRepository animateurRepository,
                           PieceActiviteRepository pieceRepository, DroitsProjet droits) {
        this.activiteRepository = activiteRepository;
        this.projetRepository = projetRepository;
        this.resultatRepository = resultatRepository;
        this.userRepository = userRepository;
        this.perimetreRepository = perimetreRepository;
        this.animateurRepository = animateurRepository;
        this.pieceRepository = pieceRepository;
        this.droits = droits;
    }

    /** Moteur des circuits : branché sur les sous-activités (absent dans les tests unitaires anciens). */
    private CircuitValidationService circuits;

    @org.springframework.beans.factory.annotation.Autowired
    public void setCircuits(CircuitValidationService circuits) {
        this.circuits = circuits;
    }

    public ActiviteResponse creerActivite(ActiviteRequest request, User user) {
        Projet projet = projet(request.projetId());
        boolean parAnimateur = planifieParAnimateur(projet, user)
                || planifieSurSonPerimetre(projet, request.perimetreId(), user);
        if (!parAnimateur) {
            verifierPlanification(projet, user);
        }
        Activite activite = new Activite();
        activite.setProjetId(projet.getId());
        activite.setStatut(StatutActivite.PLANIFIEE);
        activite.setTauxAvancement(0);
        remplir(activite, projet, request);
        if (request.parentId() != null) {
            activite.setCode(codeSousActivite());
            activite.setStatutValidation(StatutValidationActivite.SOUMISE);
            activite.setSoumiseLe(LocalDateTime.now());
            activite.setCreatedBy(user.getId());
        }
        if (parAnimateur) {
            activite.setResponsableId(user.getId());
        }
        Activite enregistree = activiteRepository.save(activite);
        if (request.parentId() != null && circuits != null) {
            // Circuit lu en base ; si l'étape du RP est sautée (le RP est l'auteur), la demande est chez la RAF.
            boolean chezLeRp = circuits.ouvrir(TypeCircuit.SOUS_ACTIVITE, enregistree.getId(), user, "DEMANDE").stream()
                    .anyMatch(e -> "ROLE_RESPONSABLE_PROGRAMMES".equals(e.getRoleValideur()));
            if (!chezLeRp) {
                enregistree.setStatutValidation(StatutValidationActivite.VALIDEE_RP);
                enregistree = activiteRepository.save(enregistree);
            }
        }
        return toResponse(enregistree);
    }

    /** Une activité se modifie tant qu'elle n'a pas démarré ; l'animateur ne modifie que les siennes. */
    public ActiviteResponse modifierActivite(UUID id, ActiviteRequest request, User user) {
        Activite activite = activite(id);
        Projet projet = projet(activite.getProjetId());
        boolean parAnimateur = planifieParAnimateur(projet, user)
                || planifieSurSonPerimetre(projet, request.perimetreId(), user);
        if (parAnimateur && !user.getId().equals(activite.getResponsableId())) {
            throw new AccessDeniedException("Un agent de terrain ne modifie que ses propres activités");
        }
        if (!parAnimateur) {
            verifierPlanification(projet, user);
        }
        if (activite.getStatut() != StatutActivite.PLANIFIEE) {
            throw new BusinessException("Une activité démarrée ne se replanifie pas ici");
        }
        remplir(activite, projet, request);
        if (parAnimateur) {
            activite.setResponsableId(user.getId());
        }
        return toResponse(activiteRepository.save(activite));
    }

    /**
     * Vrai si un animateur du projet (sans droit de gestion) planifie ses propres activités. Elles
     * lui reviennent d'office ; le projet doit être actif.
     */
    private boolean planifieParAnimateur(Projet projet, User user) {
        if (droits.estGestionnaire(projet, user)
                || !animateurRepository.existsByProjetIdAndAnimateurIdAndIsDeletedFalse(projet.getId(), user.getId())) {
            return false;
        }
        if (projet.getStatut() != StatutProjet.ACTIF) {
            throw new BusinessException("Les activités se planifient sur un projet actif");
        }
        return true;
    }

    /**
     * Vrai si le technicien ou le superviseur du périmètre choisi (sans droit de gestion) planifie une
     * activité sur ce périmètre. Elle lui revient d'office ; le projet doit être actif.
     */
    private boolean planifieSurSonPerimetre(Projet projet, UUID perimetreId, User user) {
        if (perimetreId == null || droits.estGestionnaire(projet, user)
                || !perimetreRepository.findById(perimetreId)
                        .filter(p -> !Boolean.TRUE.equals(p.getIsDeleted()) && projet.getId().equals(p.getProjetId()))
                        .map(p -> user.getId().equals(p.getSuperviseurId())
                                || user.getId().equals(p.getTechnicienId())).orElse(false)) {
            return false;
        }
        if (projet.getStatut() != StatutProjet.ACTIF) {
            throw new BusinessException("Les activités se planifient sur un projet actif");
        }
        return true;
    }

    /**
     * Vrai si l'utilisateur renseigne l'activité (fiche de suivi, liste de présence, photos) :
     * son responsable, le technicien de son périmètre, le chef de projet ou le RP.
     */
    public boolean peutRenseigner(Activite activite, User user) {
        if (user.getId().equals(activite.getResponsableId())) {
            return true;
        }
        if (activite.getPerimetreId() != null && perimetreRepository.findById(activite.getPerimetreId())
                .map(p -> user.getId().equals(p.getTechnicienId())).orElse(false)) {
            return true;
        }
        return droits.estGestionnaire(projet(activite.getProjetId()), user);
    }

    private void verifierRenseignement(Activite activite, User user) {
        if (!peutRenseigner(activite, user)) {
            throw new AccessDeniedException("Seuls le responsable de l'activité, le chef de projet et le RP la renseignent");
        }
    }

    /** Fiche de suivi : résultats, difficultés, recommandations. */
    public ActiviteResponse enregistrerFicheSuivi(UUID id, String fiche, User user) {
        Activite activite = activite(id);
        verifierRenseignement(activite, user);
        activite.setFicheSuivi(fiche == null || fiche.isBlank() ? null : fiche.trim());
        return toResponse(activiteRepository.save(activite));
    }

    /** L'activité a eu lieu. */
    public ActiviteResponse marquerRealisee(UUID id, User user) {
        Activite activite = activite(id);
        verifierRenseignement(activite, user);
        if (activite.getStatut() == StatutActivite.ANNULEE) {
            throw new BusinessException("Une activité annulée ne peut pas être réalisée");
        }
        activite.setStatut(StatutActivite.REALISEE);
        activite.setTauxAvancement(100);
        if (activite.getDateReelFin() == null) {
            activite.setDateReelFin(LocalDate.now());
        }
        return toResponse(activiteRepository.save(activite));
    }

    /** Participants comptés dans la liste de présence (seule source de ces nombres). */
    public void appliquerListePresence(Activite activite, ListePresence.Comptage comptage) {
        activite.setParticipants(comptage.participants());
        activite.setParticipantsFemmes(comptage.femmes());
        activiteRepository.save(activite);
    }

    public Activite activiteExistante(UUID id) {
        return activite(id);
    }

    /** Suppression au montage seulement. */
    public void supprimerActivite(UUID id, User user) {
        Activite activite = activite(id);
        droits.verifierMontage(projet(activite.getProjetId()), user);
        activiteRepository.delete(activite);
    }

    /** Référence SA-NNNN, unique et sans trou (séquence de la base). */
    private String codeSousActivite() {
        return String.format("SA-%04d", activiteRepository.prochainNumeroSousActivite());
    }

    private void verifierPlanification(Projet projet, User user) {
        if (projet.getStatut() == StatutProjet.BROUILLON) {
            droits.verifierMontage(projet, user);
            return;
        }
        if (projet.getStatut() != StatutProjet.ACTIF) {
            throw new BusinessException("Les activités se planifient au montage ou sur un projet actif");
        }
        if (!droits.estGestionnaire(projet, user)) {
            throw new AccessDeniedException("Seuls le RP et le chef de projet planifient les activités");
        }
    }

    private void remplir(Activite a, Projet projet, ActiviteRequest r) {
        if (r.datePrevuFin().isBefore(r.datePrevuDebut())) {
            throw new BusinessException("La fin de l'activité doit suivre son début");
        }
        if (r.datePrevuDebut().isBefore(projet.getDateDebut()) || r.datePrevuFin().isAfter(projet.getDateFin())) {
            throw new BusinessException("L'activité doit se dérouler pendant le projet (du "
                    + projet.getDateDebut() + " au " + projet.getDateFin() + ")");
        }
        if (r.parentId() != null) {
            Activite parent = activiteRepository.findById(r.parentId())
                    .filter(p -> !Boolean.TRUE.equals(p.getIsDeleted()) && projet.getId().equals(p.getProjetId()))
                    .orElseThrow(() -> new BusinessException("Cette activité n'appartient pas au projet"));
            if (parent.getParentId() != null) {
                throw new BusinessException("Une sous-activité ne peut pas être rattachée à une autre sous-activité");
            }
            if (r.parentId().equals(a.getId())) {
                throw new BusinessException("Une activité ne peut pas être son propre parent");
            }
        }
        if (r.resultatId() != null && resultatRepository.findById(r.resultatId())
                .filter(res -> res.getProjetId().equals(projet.getId())).isEmpty()) {
            throw new BusinessException("Ce résultat n'appartient pas au projet");
        }
        if (r.responsableId() != null && !userRepository.existsById(r.responsableId())) {
            throw new ResourceNotFoundException("Responsable introuvable : " + r.responsableId());
        }
        if (r.budgetAlloue() != null && r.budgetAlloue().signum() < 0) {
            throw new BusinessException("Le budget de l'activité ne peut pas être négatif");
        }
        if (r.participantsPrevus() != null && r.participantsPrevus() < 0) {
            throw new BusinessException("Le nombre de participants ne peut pas être négatif");
        }
        Perimetre perimetre = null;
        if (r.perimetreId() != null) {
            perimetre = perimetreRepository.findById(r.perimetreId())
                    .filter(pe -> !Boolean.TRUE.equals(pe.getIsDeleted()) && pe.getProjetId().equals(projet.getId()))
                    .orElseThrow(() -> new BusinessException("Ce périmètre n'appartient pas au projet"));
        }
        a.setType(r.type() != null ? r.type() : TypeActivite.ACTIVITE);
        a.setPerimetreId(r.perimetreId());
        a.setLieu(r.lieu() == null || r.lieu().isBlank() ? null : r.lieu().trim());
        a.setTitre(r.titre().trim());
        a.setDescription(r.description());
        a.setResultatId(r.resultatId());
        a.setParentId(r.parentId());
        // Sans responsable désigné, l'activité d'un périmètre revient à son technicien.
        a.setResponsableId(r.responsableId() != null ? r.responsableId()
                : perimetre != null ? perimetre.getTechnicienId() : null);
        a.setDatePrevuDebut(r.datePrevuDebut());
        a.setDatePrevuFin(r.datePrevuFin());
        a.setBudgetAlloue(r.budgetAlloue());
        a.setCible(texte(r.cible()));
        a.setParticipantsPrevus(r.participantsPrevus());
        a.setObjectifs(texte(r.objectifs()));
        a.setIndicateurs(texte(r.indicateurs()));
    }

    private static String texte(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    @Transactional(readOnly = true)
    public List<ActiviteResponse> listerActivitesProjet(UUID projetId) {
        return activiteRepository.findByProjetId(projetId).stream()
                .filter(a -> !Boolean.TRUE.equals(a.getIsDeleted()))
                .sorted(Comparator.comparing(Activite::getDatePrevuDebut))
                .map(this::toResponse)
                .toList();
    }

    /**
     * Activités du technicien ou du superviseur : celles dont il est responsable et celles
     * des périmètres qu'il suit.
     */
    @Transactional(readOnly = true)
    public List<ActiviteResponse> mesActivites(User user) {
        java.util.Set<UUID> perimetres = new java.util.HashSet<>();
        perimetreRepository.findByTechnicienIdAndIsDeletedFalseOrderByNomAsc(user.getId())
                .forEach(p -> perimetres.add(p.getId()));
        perimetreRepository.findBySuperviseurIdAndIsDeletedFalseOrderByNomAsc(user.getId())
                .forEach(p -> perimetres.add(p.getId()));
        java.util.Map<UUID, Activite> activites = new java.util.LinkedHashMap<>();
        activiteRepository.findByResponsableIdAndIsDeletedFalse(user.getId()).forEach(a -> activites.put(a.getId(), a));
        if (!perimetres.isEmpty()) {
            activiteRepository.findByPerimetreIdInAndIsDeletedFalse(perimetres)
                    .forEach(a -> activites.putIfAbsent(a.getId(), a));
        }
        return activites.values().stream()
                .sorted(Comparator.comparing(Activite::getDatePrevuDebut))
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ActiviteResponse obtenirActivite(UUID id) {
        return toResponse(activite(id));
    }

    public ActiviteResponse mettreAJourAvancement(UUID id, Integer taux, StatutActivite statut) {
        Activite activite = activite(id);
        if (taux != null) {
            if (taux < 0 || taux > 100) {
                throw new BusinessException("L'avancement est un pourcentage entre 0 et 100");
            }
            activite.setTauxAvancement(taux);
        }
        if (statut != null) {
            activite.setStatut(statut);
        }
        return toResponse(activiteRepository.save(activite));
    }

    public ActiviteResponse demarrerActivite(UUID id, LocalDate dateReelDebut) {
        Activite activite = activite(id);
        activite.setStatut(StatutActivite.EN_COURS);
        activite.setDateReelDebut(dateReelDebut != null ? dateReelDebut : LocalDate.now());
        return toResponse(activiteRepository.save(activite));
    }

    private Activite activite(UUID id) {
        return activiteRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Activité introuvable : " + id));
    }

    private Projet projet(UUID id) {
        return projetRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Projet introuvable : " + id));
    }

    public ActiviteResponse toResponse(Activite a) {
        return new ActiviteResponse(
                a.getId(),
                a.getProjetId(),
                a.getTitre(),
                a.getDescription(),
                a.getResponsableId(),
                a.getParentId(),
                a.getDatePrevuDebut(),
                a.getDatePrevuFin(),
                a.getDateReelDebut(),
                a.getDateReelFin(),
                a.getBudgetAlloue(),
                a.getStatut(),
                a.getTauxAvancement(),
                a.getCreatedAt(),
                a.getResultatId(),
                a.getResponsableId() == null ? null : userRepository.findById(a.getResponsableId())
                        .map(u -> u.getPrenom() + " " + u.getNom()).orElse(null),
                a.getType(),
                a.getPerimetreId(),
                a.getPerimetreId() == null ? null : perimetreRepository.findById(a.getPerimetreId())
                        .map(Perimetre::getNom).orElse(null),
                a.getParticipants(),
                a.getParticipantsFemmes(),
                a.getLieu(),
                a.getFicheSuivi(),
                a.getId() == null ? null : pieceRepository
                        .findByActiviteIdAndTypeAndIsDeletedFalse(a.getId(), TypePiece.LISTE_PRESENCE).stream()
                        .findFirst().map(p -> p.getNom()).orElse(null),
                a.getId() == null ? 0 : pieceRepository.countByActiviteIdAndTypeAndIsDeletedFalse(a.getId(), TypePiece.PHOTO),
                a.getCible(), a.getParticipantsPrevus(), a.getObjectifs(), a.getIndicateurs());
    }
}
