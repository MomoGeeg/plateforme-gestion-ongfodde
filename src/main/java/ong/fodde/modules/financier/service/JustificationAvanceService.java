package ong.fodde.modules.financier.service;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import ong.fodde.modules.auth.entity.Role;
import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.auth.repository.UserRepository;
import ong.fodde.modules.circuits.dto.CircuitDtos.LigneAValider;
import ong.fodde.modules.circuits.entity.TypeCircuit;
import ong.fodde.modules.circuits.service.CircuitValidationService;
import ong.fodde.modules.circuits.service.CircuitValidationService.Avancement;
import ong.fodde.modules.financier.entity.Avance;
import ong.fodde.modules.financier.entity.JustificationAvance;
import ong.fodde.modules.financier.entity.PieceJustification;
import ong.fodde.modules.financier.entity.StatutAvance;
import ong.fodde.modules.financier.entity.StatutJustification;
import ong.fodde.modules.financier.repository.AvanceRepository;
import ong.fodde.modules.financier.repository.JustificationAvanceRepository;
import ong.fodde.modules.financier.repository.PieceJustificationRepository;
import ong.fodde.modules.ged.service.StockageFichierService;
import ong.fodde.shared.exception.BusinessException;
import ong.fodde.modules.projets.repository.ActiviteRepository;
import ong.fodde.modules.projets.repository.ProjetRepository;
import ong.fodde.shared.exception.ResourceNotFoundException;

/**
 * Justificatifs d'avance. Le bénéficiaire (ou le comptable, la RAF) dépose montant, date et pièces ;
 * le justificatif passe par le circuit JUSTIFICATIF du moteur ; une fois validé, il est imputé sur l'avance.
 */
@Service
@Transactional
public class JustificationAvanceService {

    /** Rôles qui peuvent déposer un justificatif pour l'avance de quelqu'un d'autre. */
    private static final List<String> GESTION = List.of("ROLE_COMPTABLE", "ROLE_RAF", "ROLE_ADMIN");
    private static final long TAILLE_MAX = 10L * 1024 * 1024;
    private static final Map<String, String> TYPES = Map.of(
            "pdf", "application/pdf", "jpg", "image/jpeg", "jpeg", "image/jpeg", "png", "image/png");

    public record Piece(UUID id, String nom, String typeFichier, Long taille) {
    }

    public record JustificationResponse(UUID id, UUID avanceId, BigDecimal montant, LocalDate dateJustification,
                                        String commentaire, StatutJustification statut, String motifRenvoi,
                                        UUID soumisPar, LocalDateTime soumisLe, List<Piece> pieces) {
    }

    public record Fichier(String nom, String contentType, byte[] contenu) {
    }

    private final JustificationAvanceRepository justifications;
    private final PieceJustificationRepository pieces;
    private final AvanceRepository avances;
    private final AvanceService avanceService;
    private final UserRepository users;
    private final CircuitValidationService circuits;
    private final StockageFichierService stockage;
    private final ActiviteRepository activites;
    private final ProjetRepository projets;

    public JustificationAvanceService(JustificationAvanceRepository justifications, PieceJustificationRepository pieces,
                                      AvanceRepository avances, AvanceService avanceService, UserRepository users,
                                      CircuitValidationService circuits, StockageFichierService stockage,
                                      ActiviteRepository activites, ProjetRepository projets) {
        this.justifications = justifications;
        this.pieces = pieces;
        this.avances = avances;
        this.avanceService = avanceService;
        this.users = users;
        this.circuits = circuits;
        this.stockage = stockage;
        this.activites = activites;
        this.projets = projets;
    }

    /** Dépôt d'un justificatif : au moins une pièce, montant dans la limite du reste à justifier. */
    public JustificationResponse soumettre(UUID avanceId, BigDecimal montant, LocalDate date, String commentaire,
                                           List<MultipartFile> fichiers, User user) {
        Avance avance = avances.findById(avanceId)
                .orElseThrow(() -> new ResourceNotFoundException("Avance introuvable : " + avanceId));
        if (!user.getId().equals(avance.getBeneficiaireId()) && !aUnRole(user, GESTION)) {
            throw new AccessDeniedException("Seul le bénéficiaire de l'avance, le comptable ou la RAF la justifient");
        }
        if (avance.getStatut() == StatutAvance.SOLDEE) {
            throw new BusinessException("Cette avance est déjà soldée");
        }
        if (montant == null || montant.signum() <= 0) {
            throw new BusinessException("Indiquez le montant justifié");
        }
        BigDecimal reste = resteAJustifier(avance);
        if (montant.compareTo(reste) > 0) {
            throw new BusinessException("Le montant dépasse le reste à justifier (" + reste.toPlainString() + " F)");
        }
        List<MultipartFile> valides = fichiers == null ? List.of()
                : fichiers.stream().filter(f -> f != null && !f.isEmpty()).toList();
        if (valides.isEmpty()) {
            throw new BusinessException("Joignez au moins une pièce justificative");
        }
        JustificationAvance j = new JustificationAvance();
        j.setAvanceId(avanceId);
        j.setMontant(montant);
        j.setDateJustification(date == null ? LocalDate.now() : date);
        j.setCommentaire(commentaire == null || commentaire.isBlank() ? null : commentaire.trim());
        j.setSoumisPar(user.getId());
        JustificationAvance enregistre = justifications.save(j);
        for (MultipartFile f : valides) {
            enregistrerPiece(enregistre, f, user);
        }
        circuits.ouvrir(TypeCircuit.JUSTIFICATIF, enregistre.getId(), user, "DEMANDE");
        return toResponse(enregistre);
    }

    /** Validation de l'étape attendue ; à la fin du circuit, le montant est imputé sur l'avance. */
    public void valider(UUID id, User user) {
        JustificationAvance j = enAttente(id);
        Avancement avancement = circuits.valider(TypeCircuit.JUSTIFICATIF, id, user, null);
        if (avancement.terminee()) {
            j.setStatut(StatutJustification.VALIDEE);
            j.setValidePar(user.getId());
            j.setDateValidation(LocalDateTime.now());
            justifications.save(j);
            avanceService.imputerJustification(j.getAvanceId(), j.getMontant(), j.getDateJustification());
        }
    }

    /** Renvoi au déposant, motif obligatoire ; il peut déposer un nouveau justificatif. */
    public void renvoyer(UUID id, String motif, User user) {
        JustificationAvance j = enAttente(id);
        if (motif == null || motif.isBlank()) {
            throw new BusinessException("Le motif du renvoi est obligatoire");
        }
        circuits.renvoyer(TypeCircuit.JUSTIFICATIF, id, user, motif.trim());
        j.setStatut(StatutJustification.RENVOYEE);
        j.setMotifRenvoi(motif.trim());
        justifications.save(j);
    }

    @Transactional(readOnly = true)
    public List<JustificationResponse> lister(UUID avanceId, User user) {
        Avance avance = avances.findById(avanceId)
                .orElseThrow(() -> new ResourceNotFoundException("Avance introuvable : " + avanceId));
        verifierLecture(avance, user);
        return justifications.findByAvanceIdAndIsDeletedFalseOrderByCreatedAtAsc(avanceId).stream()
                .map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public Fichier telecharger(UUID justificationId, UUID pieceId, User user) {
        JustificationAvance j = justifications.findById(justificationId)
                .orElseThrow(() -> new ResourceNotFoundException("Justificatif introuvable"));
        verifierLecture(avances.findById(j.getAvanceId()).orElseThrow(), user);
        PieceJustification p = pieces.findById(pieceId)
                .filter(x -> x.getJustificationId().equals(justificationId))
                .orElseThrow(() -> new ResourceNotFoundException("Pièce introuvable"));
        return new Fichier(p.getNom(), TYPES.getOrDefault(p.getTypeFichier(), "application/octet-stream"),
                stockage.lire(p.getChemin()));
    }

    /** Détail pour les listes « À valider » du moteur. */
    @Transactional(readOnly = true)
    public Optional<LigneAValider> ligne(UUID id) {
        return justifications.findById(id).map(j -> {
            Avance a = avances.findById(j.getAvanceId()).orElse(null);
            String ref = a == null ? null : refAvance(a);
            String demandeur = j.getSoumisPar() == null ? null : users.findById(j.getSoumisPar())
                    .map(u -> (u.getPrenom() + " " + u.getNom()).trim()).orElse(null);
            String projet = a == null || a.getProjetId() == null ? null
                    : projets.findById(a.getProjetId()).map(x -> x.getTitre()).orElse(null);
            String objet = "Justificatif" + (a == null || a.getMotif() == null ? "" : " · " + a.getMotif());
            return new LigneAValider(ref, objet, demandeur, projet, j.getMontant(), null, j.getCreatedAt());
        });
    }

    // ── Outils ──────────────────────────────────────────────────────────────

    private JustificationAvance enAttente(UUID id) {
        JustificationAvance j = justifications.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Justificatif introuvable : " + id));
        if (j.getStatut() != StatutJustification.EN_ATTENTE) {
            throw new BusinessException("Ce justificatif n'attend plus de décision");
        }
        return j;
    }

    /** Reste à justifier : montant de l'avance, moins le justifié validé et les justificatifs en attente. */
    private BigDecimal resteAJustifier(Avance avance) {
        BigDecimal enAttente = justifications.findByAvanceIdAndIsDeletedFalseOrderByCreatedAtAsc(avance.getId()).stream()
                .filter(j -> j.getStatut() == StatutJustification.EN_ATTENTE)
                .map(JustificationAvance::getMontant).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal justifie = avance.getMontantJustifie() == null ? BigDecimal.ZERO : avance.getMontantJustifie();
        return avance.getMontant().subtract(justifie).subtract(enAttente);
    }

    private void enregistrerPiece(JustificationAvance j, MultipartFile f, User user) {
        String nom = f.getOriginalFilename() == null ? "piece" : f.getOriginalFilename();
        String extension = nom.contains(".") ? nom.substring(nom.lastIndexOf('.') + 1).toLowerCase() : "";
        if (!TYPES.containsKey(extension)) {
            throw new BusinessException("Pièce refusée : PDF, JPG ou PNG seulement");
        }
        if (f.getSize() > TAILLE_MAX) {
            throw new BusinessException("Pièce trop lourde (10 Mo au plus)");
        }
        String chemin = "avances/" + j.getAvanceId() + "/justifications/" + j.getId() + "/" + UUID.randomUUID() + "." + extension;
        try {
            stockage.deposer(chemin, f.getBytes(), TYPES.get(extension));
        } catch (IOException e) {
            throw new BusinessException("Lecture de la pièce impossible");
        }
        PieceJustification p = new PieceJustification();
        p.setJustificationId(j.getId());
        p.setNom(nom.length() > 255 ? nom.substring(0, 255) : nom);
        p.setChemin(chemin);
        p.setTypeFichier(extension);
        p.setTaille(f.getSize());
        p.setAjoutePar(user.getId());
        pieces.save(p);
    }

    private void verifierLecture(Avance avance, User user) {
        if (!user.getId().equals(avance.getBeneficiaireId()) && !aUnRole(user, List.of("ROLE_COMPTABLE", "ROLE_RAF", "ROLE_SE", "ROLE_ADMIN"))) {
            throw new AccessDeniedException("Cette avance ne vous concerne pas");
        }
    }

    /** Référence : code de la sous-activité d'origine, sinon vide (mission : la mission garde le lien). */
    private String refAvance(Avance a) {
        return a.getSousActiviteId() == null ? null
                : activites.findById(a.getSousActiviteId()).map(x -> x.getCode()).orElse(null);
    }

    private JustificationResponse toResponse(JustificationAvance j) {
        return new JustificationResponse(j.getId(), j.getAvanceId(), j.getMontant(), j.getDateJustification(),
                j.getCommentaire(), j.getStatut(), j.getMotifRenvoi(), j.getSoumisPar(), j.getCreatedAt(),
                pieces.findByJustificationIdAndIsDeletedFalseOrderByCreatedAtAsc(j.getId()).stream()
                        .map(p -> new Piece(p.getId(), p.getNom(), p.getTypeFichier(), p.getTaille())).toList());
    }

    private static boolean aUnRole(User user, List<String> roles) {
        return user.getRoles() != null && user.getRoles().stream().map(Role::getNom).anyMatch(roles::contains);
    }
}
