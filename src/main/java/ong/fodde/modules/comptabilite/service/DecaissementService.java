package ong.fodde.modules.comptabilite.service;

import static ong.fodde.modules.comptabilite.service.Sql.dec;
import static ong.fodde.modules.comptabilite.service.Sql.entier;
import static ong.fodde.modules.comptabilite.service.Sql.jour;
import static ong.fodde.modules.comptabilite.service.Sql.lng;
import static ong.fodde.modules.comptabilite.service.Sql.str;
import static ong.fodde.modules.comptabilite.service.Sql.uuid;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import jakarta.persistence.EntityManager;
import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.Decaissement;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.DecaissementsPage;
import ong.fodde.shared.exception.BusinessException;

/**
 * Décaissements des appels de fonds validés, ligne par ligne. Payer une ligne crée la sortie de trésorerie
 * (mouvement d'origine APPEL_FONDS) et ouvre le délai de justification (parametres_financiers,
 * 14 jours par défaut). Justifier joint le justificatif à ce mouvement.
 */
@Service
@Transactional
public class DecaissementService {

    /** Onglets : A_PAYER, A_JUSTIFIER, JUSTIFIES. */
    static final Set<String> ONGLETS = Set.of("A_PAYER", "A_JUSTIFIER", "JUSTIFIES");

    private static final String SELECT = "select l.id, d.id, a.id, a.numero, l.ordre, l.beneficiaire, l.objet, "
            + "coalesce(p.nom_court, p.titre), " + ComptesService.IMPUTATION + ", l.montant, coalesce(d.mode, l.mode_decaissement), "
            + "cast(a.valide_le as date), d.date_paiement, d.date_limite_justification, d.date_justification, coalesce(d.compte_id, a.compte_id) "
            + "from lignes_appel_fonds l join appels_fonds a on a.id = l.appel_fonds_id "
            + "left join decaissements_af d on d.ligne_appel_fonds_id = l.id"
            + ComptesService.joinImputation("l.ligne_budget_id")
            + "left join projets p on p.id = lb.projet_id "
            + "where l.is_deleted = false and a.is_deleted = false ";

    private static final String A_PAYER = "and d.id is null and a.statut in ('VALIDE', 'DECAISSE_PARTIEL') ";

    private final EntityManager em;
    private final ComptesService comptes;
    private final Pieces pieces;

    public DecaissementService(EntityManager em, ComptesService comptes, Pieces pieces) {
        this.em = em;
        this.comptes = comptes;
        this.pieces = pieces;
    }

    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public DecaissementsPage page(String onglet, LocalDate aujourdhui) {
        String o = onglet == null ? "A_PAYER" : onglet;
        if (!ONGLETS.contains(o)) {
            throw new BusinessException("Onglet inconnu");
        }
        String filtre = switch (o) {
            case "A_PAYER" -> A_PAYER + "order by a.valide_le, a.numero, l.ordre";
            case "A_JUSTIFIER" -> "and d.statut = 'PAYE' order by d.date_limite_justification, a.numero, l.ordre";
            default -> "and d.statut = 'JUSTIFIE' order by d.date_justification desc, a.numero, l.ordre";
        };
        List<Object[]> rows = em.createNativeQuery(SELECT + filtre).getResultList();
        return new DecaissementsPage(compter(A_PAYER), compter("and d.statut = 'PAYE' "),
                compter("and d.statut = 'JUSTIFIE' "), rows.stream().map(r -> ligne(r, aujourdhui)).toList());
    }

    /** Lignes à payer, les plus anciennes d'abord (tableau de bord). */
    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public List<Decaissement> aPayer(LocalDate aujourdhui) {
        List<Object[]> rows = em.createNativeQuery(SELECT + A_PAYER + "order by a.valide_le, a.numero, l.ordre").getResultList();
        return rows.stream().map(r -> ligne(r, aujourdhui)).toList();
    }

    private long compter(String filtre) {
        return lng(em.createNativeQuery("select count(*) from lignes_appel_fonds l join appels_fonds a on a.id = l.appel_fonds_id "
                + "left join decaissements_af d on d.ligne_appel_fonds_id = l.id where l.is_deleted = false and a.is_deleted = false "
                + filtre).getSingleResult());
    }

    private static Decaissement ligne(Object[] r, LocalDate aujourdhui) {
        LocalDate limite = jour(r[13]);
        LocalDate justifie = jour(r[14]);
        String echeance = r[1] == null || justifie != null ? null : Montants.echeance(limite, aujourdhui);
        return new Decaissement(uuid(r[0]), uuid(r[1]), uuid(r[2]), str(r[3]), entier(r[4]), str(r[5]), str(r[6]),
                str(r[7]), str(r[8]), dec(r[9]), str(r[10]), jour(r[11]), jour(r[12]), limite, justifie, echeance, uuid(r[15]));
    }

    /**
     * Paie une ligne : compte débité, mode, référence (n° de décharge, de chèque ou de virement), date et pièce.
     * Crée le mouvement de sortie et passe l'appel en DECAISSE_PARTIEL ou DECAISSE ; la facture d'un bon de
     * commande passe le bon en PAYE.
     */
    public UUID payer(UUID ligneId, UUID compteId, String mode, String reference, LocalDate date, MultipartFile piece, User user) {
        if (!AppelFondsService.MODES.contains(mode)) {
            throw new BusinessException("Mode de paiement invalide");
        }
        if (reference == null || reference.isBlank()) {
            throw new BusinessException(switch (mode) {
                case "ESPECES" -> "Le n° de décharge est obligatoire";
                case "CHEQUE" -> "Le n° de chèque est obligatoire";
                default -> "La référence du virement est obligatoire";
            });
        }
        LocalDate jour = date == null ? LocalDate.now() : date;
        if (jour.isAfter(LocalDate.now())) {
            throw new BusinessException("La date de paiement ne peut pas être dans le futur");
        }
        @SuppressWarnings("unchecked")
        List<Object[]> rows = em.createNativeQuery(
                "select l.appel_fonds_id, l.montant, l.objet, l.beneficiaire, a.numero, a.statut, l.ligne_budget_id, lb.projet_id, "
                + "l.origine, l.origine_id, exists (select 1 from decaissements_af d where d.ligne_appel_fonds_id = l.id) "
                + "from lignes_appel_fonds l join appels_fonds a on a.id = l.appel_fonds_id "
                + "left join lignes_budget_projet lb on lb.id = l.ligne_budget_id "
                + "where l.id = :id and l.is_deleted = false and a.is_deleted = false for update of l")
                .setParameter("id", ligneId).getResultList();
        if (rows.isEmpty()) {
            throw new BusinessException("Ligne d'appel de fonds introuvable");
        }
        Object[] l = rows.get(0);
        if (Sql.bool(l[10])) {
            throw new BusinessException("Cette ligne est déjà payée");
        }
        String statut = str(l[5]);
        if (!"VALIDE".equals(statut) && !"DECAISSE_PARTIEL".equals(statut)) {
            throw new BusinessException("L'appel de fonds n'est pas validé");
        }
        comptes.compte(compteId);
        comptes.verifierNonRapproche(compteId, jour);
        BigDecimal montant = dec(l[1]);
        UUID appelId = uuid(l[0]);
        Pieces.Depot depot = pieces.deposer("decaissements/" + ligneId, piece);
        int delai = comptes.parametreEntier("delai_justification_jours", 14);

        UUID decId = UUID.randomUUID();
        em.createNativeQuery("insert into decaissements_af (id, ligne_appel_fonds_id, compte_id, date_paiement, mode, reference, "
                + "piece_chemin, piece_nom, paye_par, date_limite_justification, statut) values (:id, :l, :c, :d, :m, :r, :pc, :pn, :u, :lim, 'PAYE')")
                .setParameter("id", decId).setParameter("l", ligneId).setParameter("c", compteId).setParameter("d", jour)
                .setParameter("m", mode).setParameter("r", reference.trim())
                .setParameter("pc", depot == null ? null : depot.chemin()).setParameter("pn", depot == null ? null : depot.nom())
                .setParameter("u", user.getId()).setParameter("lim", jour.plusDays(delai)).executeUpdate();

        String beneficiaire = str(l[3]);
        String libelle = str(l[4]) + " · " + str(l[2]) + (beneficiaire == null ? "" : " · " + beneficiaire);
        em.createNativeQuery("insert into mouvements_tresorerie (id, compte_id, date_mouvement, libelle, projet_id, sortie, origine, "
                + "appel_fonds_id, decaissement_af_id, ligne_budget_id, reference, created_by) "
                + "values (gen_random_uuid(), :c, :d, :lib, :p, :m, 'APPEL_FONDS', :a, :dec, :lb, :r, :u)")
                .setParameter("c", compteId).setParameter("d", jour).setParameter("lib", tronquer(libelle, 250))
                .setParameter("p", uuid(l[7])).setParameter("m", montant).setParameter("a", appelId).setParameter("dec", decId)
                .setParameter("lb", uuid(l[6])).setParameter("r", reference.trim()).setParameter("u", user.getId()).executeUpdate();

        comptes.reporterSurReleves(compteId, jour, montant.negate());

        em.createNativeQuery("update appels_fonds set statut = case when exists (select 1 from lignes_appel_fonds l "
                + "where l.appel_fonds_id = :a and l.is_deleted = false and not exists (select 1 from decaissements_af d "
                + "where d.ligne_appel_fonds_id = l.id)) then 'DECAISSE_PARTIEL' else 'DECAISSE' end, updated_at = now() where id = :a")
                .setParameter("a", appelId).executeUpdate();
        if ("FACTURE".equals(str(l[8]))) {
            em.createNativeQuery("update bons_commande set statut = 'PAYE', updated_at = now() where id = :id and statut = 'FACTURE'")
                    .setParameter("id", uuid(l[9])).executeUpdate();
        }
        return decId;
    }

    /** Joint le justificatif au paiement (obligatoire) et clôt la ligne. */
    public void justifier(UUID decaissementId, MultipartFile justificatif, User user) {
        Object statut = em.createNativeQuery("select statut from decaissements_af where id = :id")
                .setParameter("id", decaissementId).getResultList().stream().findFirst().orElse(null);
        if (statut == null) {
            throw new BusinessException("Paiement introuvable");
        }
        if (!"PAYE".equals(statut)) {
            throw new BusinessException("Ce paiement est déjà justifié");
        }
        Pieces.Depot depot = pieces.deposer("justificatifs/" + decaissementId, justificatif);
        if (depot == null) {
            throw new BusinessException("Joignez le justificatif");
        }
        em.createNativeQuery("update decaissements_af set statut = 'JUSTIFIE', date_justification = current_date, justifie_par = :u, "
                + "updated_at = now() where id = :id").setParameter("u", user.getId()).setParameter("id", decaissementId).executeUpdate();
        em.createNativeQuery("update mouvements_tresorerie set piece_chemin = :c, piece_nom = :n, updated_at = now() "
                + "where decaissement_af_id = :id and is_deleted = false")
                .setParameter("c", depot.chemin()).setParameter("n", depot.nom()).setParameter("id", decaissementId).executeUpdate();
    }

    /** Pièce de paiement (décharge, chèque, avis de virement). */
    @Transactional(readOnly = true)
    public Fichier piece(UUID decaissementId) {
        @SuppressWarnings("unchecked")
        List<Object[]> r = em.createNativeQuery("select piece_chemin, piece_nom from decaissements_af where id = :id")
                .setParameter("id", decaissementId).getResultList();
        if (r.isEmpty() || r.get(0)[0] == null) {
            throw new BusinessException("Aucune pièce jointe");
        }
        String chemin = str(r.get(0)[0]);
        return new Fichier(str(r.get(0)[1]), Pieces.type(chemin), pieces.lire(chemin));
    }

    /** Fichier à renvoyer au navigateur. */
    public record Fichier(String nom, String type, byte[] contenu) {
    }

    static String tronquer(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
