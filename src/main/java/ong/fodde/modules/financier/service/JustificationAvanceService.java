package ong.fodde.modules.financier.service;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import ong.fodde.modules.auth.entity.Role;
import ong.fodde.modules.auth.entity.User;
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
    private final StockageFichierService stockage;

    public JustificationAvanceService(JustificationAvanceRepository justifications, PieceJustificationRepository pieces,
                                      AvanceRepository avances, AvanceService avanceService,
                                      StockageFichierService stockage) {
        this.justifications = justifications;
        this.pieces = pieces;
        this.avances = avances;
        this.avanceService = avanceService;
        this.stockage = stockage;
    }

    /** Dépôt d'un justificatif : au moins une pièce, montant dans la limite du reste à justifier ; imputé aussitôt. */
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
        // Un justificatif ne se valide pas : il est imputé sur l'avance dès son dépôt avec ses pièces.
        j.setStatut(StatutJustification.VALIDEE);
        j.setValidePar(user.getId());
        j.setDateValidation(LocalDateTime.now());
        JustificationAvance enregistre = justifications.save(j);
        for (MultipartFile f : valides) {
            enregistrerPiece(enregistre, f, user);
        }
        avanceService.imputerJustification(avanceId, montant, enregistre.getDateJustification());
        return toResponse(enregistre);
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

    // ── Outils ──────────────────────────────────────────────────────────────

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
