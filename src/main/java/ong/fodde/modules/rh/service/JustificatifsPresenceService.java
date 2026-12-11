package ong.fodde.modules.rh.service;

import static ong.fodde.modules.rh.service.RhSql.instant;
import static ong.fodde.modules.rh.service.RhSql.jour;
import static ong.fodde.modules.rh.service.RhSql.texte;
import static ong.fodde.modules.rh.service.RhSql.uuid;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.circuits.dto.CircuitDtos.LigneAValider;
import ong.fodde.modules.circuits.entity.TypeCircuit;
import ong.fodde.modules.circuits.service.CircuitValidationService;
import ong.fodde.modules.ged.service.StockageFichierService;
import ong.fodde.modules.rh.dto.PresenceDtos.StatutPresence;
import ong.fodde.modules.rh.service.PresenceCalcul.Fiche;
import ong.fodde.modules.rh.service.PresenceCalcul.Journee;
import ong.fodde.modules.rh.service.PresenceCalcul.Periode;
import ong.fodde.shared.exception.BusinessException;
import ong.fodde.shared.exception.ResourceNotFoundException;
import ong.fodde.shared.securite.AccesPersonnel;

/**
 * Justificatifs de présence : la personne connectée justifie une de ses absences ou un de ses retards
 * (texte obligatoire, document facultatif). Le justificatif passe par le circuit PRESENCE du moteur
 * (RAF ; pour la RAF elle-même, la ligne de repli). Validé : le jour passe à « Justifié : Oui ».
 */
@Service
@Transactional
public class JustificatifsPresenceService {

    public record Depose(UUID id, String statut) {
    }

    public record Document(String nom, String contentType, byte[] contenu) {
    }

    record Reference(UUID id, UUID employeId, LocalDate date, String statut) {
    }

    /** Justificatif tel que le voit celui qui décide (ou la personne concernée). */
    public record Detail(UUID id, String employe, String poste, LocalDate date, String nature, String texte,
                         String statut, String motifRefus, String documentNom, LocalDateTime deposeLe) {
    }

    static final long TAILLE_MAX = 10L * 1024 * 1024;
    static final Map<String, String> TYPES = Map.of(
            "pdf", "application/pdf", "jpg", "image/jpeg", "jpeg", "image/jpeg", "png", "image/png");
    private static final String[] ROLES_LECTURE = {"ROLE_RAF", "ROLE_RH", "ROLE_SE", "ROLE_ADMIN"};
    private static final DateTimeFormatter JOUR = DateTimeFormatter.ofPattern("EEE d MMM", Locale.FRENCH);

    @PersistenceContext
    private EntityManager em;

    private final PresenceCalcul calcul;
    private final VerrouPresences verrou;
    private final CircuitValidationService circuits;
    private final StockageFichierService stockage;
    private final AccesPersonnel acces;

    public JustificatifsPresenceService(PresenceCalcul calcul, VerrouPresences verrou,
                                        CircuitValidationService circuits, StockageFichierService stockage,
                                        AccesPersonnel acces) {
        this.calcul = calcul;
        this.verrou = verrou;
        this.circuits = circuits;
        this.stockage = stockage;
        this.acces = acces;
    }

    // ── Dépôt ────────────────────────────────────────────────────────────

    public Depose deposer(User user, LocalDate date, String texte, MultipartFile fichier, LocalDate aujourdhui) {
        if (date == null || date.isAfter(aujourdhui)) {
            throw new BusinessException("Choisissez un jour passé.");
        }
        if (texte == null || texte.isBlank()) {
            throw new BusinessException("Expliquez le motif du retard ou de l'absence.");
        }
        verrou.verifierOuvert(date, date, "dépôt d'un justificatif");
        Fiche fiche = calcul.fiches(null).stream()
                .filter(f -> user.getId().equals(f.userId()))
                .findFirst()
                .orElseThrow(() -> new BusinessException("Aucune fiche employé active n'est reliée à votre compte."));
        UUID employeId = fiche.employe().id();
        Periode p = calcul.calculer(date, date, aujourdhui, employeId);
        Journee j = p.de(employeId).get(date);
        if (j == null || !PresencesService.peutDeposer(j)) {
            throw new BusinessException(j != null && j.justificatif() != null
                    ? "Un justificatif est déjà en attente ou validé pour ce jour."
                    : "Ce jour n'est ni une absence ni un retard à justifier.");
        }
        String nature = j.statut() == StatutPresence.ABSENT ? "ABSENCE" : "RETARD";

        UUID id = UUID.randomUUID();
        String chemin = null;
        String nom = null;
        String extension = null;
        Long taille = null;
        if (fichier != null && !fichier.isEmpty()) {
            if (fichier.getSize() > TAILLE_MAX) {
                throw new BusinessException("Fichier trop volumineux (10 Mo maximum).");
            }
            extension = extension(fichier.getOriginalFilename());
            if (!TYPES.containsKey(extension)) {
                throw new BusinessException("Format non accepté : PDF, JPG ou PNG uniquement.");
            }
            chemin = "presences/" + employeId + "/" + id + "." + extension;
            nom = nomPropre(fichier.getOriginalFilename());
            taille = fichier.getSize();
            try {
                stockage.deposer(chemin, fichier.getBytes(), TYPES.get(extension));
            } catch (IOException e) {
                throw new BusinessException("Lecture du fichier impossible.");
            }
        }
        jakarta.persistence.Query q = em.createNativeQuery(
                "insert into justificatifs_presence (id, employe_id, date, nature, texte, document_chemin, document_nom, "
                + "document_type, document_taille, statut, depose_par, created_at) values (:id, :e, :d, :n, :t, "
                + (chemin == null ? "null, null, null, null" : ":c, :nom, :ext, :taille")
                + ", 'EN_ATTENTE', :u, :le)")
                .setParameter("id", id).setParameter("e", employeId).setParameter("d", date)
                .setParameter("n", nature).setParameter("t", texte.trim()).setParameter("u", user.getId())
                .setParameter("le", LocalDateTime.now());
        if (chemin != null) {
            q.setParameter("c", chemin).setParameter("nom", nom).setParameter("ext", extension)
                    .setParameter("taille", taille);
        }
        q.executeUpdate();
        circuits.ouvrir(TypeCircuit.PRESENCE, id, user, "DEMANDE");
        return new Depose(id, "EN_ATTENTE");
    }

    // ── Décision (circuit PRESENCE) ──────────────────────────────────────

    public void valider(UUID id, User user) {
        Reference r = reference(id);
        verifierEnAttente(r);
        verrou.verifierOuvert(r.date(), r.date(), "validation d'un justificatif");
        if (circuits.valider(TypeCircuit.PRESENCE, id, user, null).terminee()) {
            em.createNativeQuery("update justificatifs_presence set statut = 'VALIDE', decide_par = :u, decide_le = :le "
                    + "where id = :id")
                    .setParameter("u", user.getId()).setParameter("le", LocalDateTime.now()).setParameter("id", id)
                    .executeUpdate();
        }
    }

    /** Refus : motif obligatoire ; le jour reste « Non », l'agent peut déposer un nouveau justificatif. */
    public void refuser(UUID id, User user, String motif) {
        Reference r = reference(id);
        verifierEnAttente(r);
        verrou.verifierOuvert(r.date(), r.date(), "refus d'un justificatif");
        circuits.rejeter(TypeCircuit.PRESENCE, id, user, motif);
        em.createNativeQuery("update justificatifs_presence set statut = 'REFUSE', motif_refus = :m, decide_par = :u, "
                + "decide_le = :le where id = :id")
                .setParameter("m", motif.trim()).setParameter("u", user.getId())
                .setParameter("le", LocalDateTime.now()).setParameter("id", id)
                .executeUpdate();
    }

    private static void verifierEnAttente(Reference r) {
        if (!"EN_ATTENTE".equals(r.statut())) {
            throw new BusinessException("Ce justificatif n'attend plus de décision.");
        }
    }

    @Transactional(readOnly = true)
    public Optional<LigneAValider> ligne(UUID id) {
        @SuppressWarnings("unchecked")
        List<Object[]> l = em.createNativeQuery(
                "select j.nature, j.date, j.created_at, trim(coalesce(e.prenom, '') || ' ' || coalesce(e.nom, '')) "
                + "from justificatifs_presence j join employes e on e.id = j.employe_id where j.id = :id")
                .setParameter("id", id).getResultList();
        if (l.isEmpty()) {
            return Optional.empty();
        }
        Object[] x = l.get(0);
        String objet = ("ABSENCE".equals(texte(x[0])) ? "Absence du " : "Retard du ") + jour(x[1]).format(JOUR);
        return Optional.of(new LigneAValider(null, objet, texte(x[3]), null, null, null, instant(x[2])));
    }

    // ── Lecture ──────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    Reference reference(UUID id) {
        @SuppressWarnings("unchecked")
        List<Object[]> l = em.createNativeQuery("select id, employe_id, date, statut from justificatifs_presence where id = :id")
                .setParameter("id", id).getResultList();
        if (l.isEmpty()) {
            throw new ResourceNotFoundException("Justificatif introuvable : " + id);
        }
        Object[] x = l.get(0);
        return new Reference(uuid(x[0]), uuid(x[1]), jour(x[2]), texte(x[3]));
    }

    @Transactional(readOnly = true)
    public Detail detail(UUID id, User user) {
        @SuppressWarnings("unchecked")
        List<Object[]> l = em.createNativeQuery(
                "select j.id, trim(coalesce(e.prenom, '') || ' ' || coalesce(e.nom, '')), e.poste, j.date, j.nature, "
                + "j.texte, j.statut, j.motif_refus, j.document_nom, j.created_at, e.user_id "
                + "from justificatifs_presence j join employes e on e.id = j.employe_id where j.id = :id")
                .setParameter("id", id).getResultList();
        if (l.isEmpty()) {
            throw new ResourceNotFoundException("Justificatif introuvable : " + id);
        }
        Object[] x = l.get(0);
        verifierLecture(id, uuid(x[10]), user);
        return new Detail(uuid(x[0]), texte(x[1]), texte(x[2]), jour(x[3]), texte(x[4]), texte(x[5]), texte(x[6]),
                texte(x[7]), texte(x[8]), instant(x[9]));
    }

    /** Lecture : la personne concernée, la RAF, les RH, la direction, l'admin, ou qui doit décider. */
    private void verifierLecture(UUID id, UUID userConcerne, User user) {
        boolean lui = user.getId().equals(userConcerne);
        if (!lui && !acces.aUnRole(user, ROLES_LECTURE) && !circuits.peutDecider(user, TypeCircuit.PRESENCE, id)) {
            throw new AccessDeniedException("Justificatif réservé à la personne concernée et à ceux qui décident.");
        }
    }

    @Transactional(readOnly = true)
    public Document document(UUID id, User user) {
        @SuppressWarnings("unchecked")
        List<Object[]> l = em.createNativeQuery(
                "select j.document_chemin, j.document_nom, j.document_type, e.user_id from justificatifs_presence j "
                + "join employes e on e.id = j.employe_id where j.id = :id")
                .setParameter("id", id).getResultList();
        if (l.isEmpty()) {
            throw new ResourceNotFoundException("Justificatif introuvable : " + id);
        }
        Object[] x = l.get(0);
        verifierLecture(id, uuid(x[3]), user);
        if (x[0] == null) {
            throw new ResourceNotFoundException("Aucun document joint à ce justificatif.");
        }
        return new Document(texte(x[1]), TYPES.getOrDefault(texte(x[2]), "application/octet-stream"),
                stockage.lire(texte(x[0])));
    }

    static String extension(String nom) {
        if (nom == null) {
            return "";
        }
        int point = nom.lastIndexOf('.');
        return point < 0 ? "" : nom.substring(point + 1).toLowerCase(Locale.ROOT);
    }

    static String nomPropre(String nom) {
        String n = nom == null ? "justificatif" : nom.replaceAll("[\\\\/:*?\"<>|\\r\\n]+", "_").trim();
        if (n.isEmpty()) {
            n = "justificatif";
        }
        return n.length() > 255 ? n.substring(n.length() - 255) : n;
    }
}
