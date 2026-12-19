package ong.fodde.modules.comptabilite.service;

import static ong.fodde.modules.comptabilite.service.Sql.bool;
import static ong.fodde.modules.comptabilite.service.Sql.dec;
import static ong.fodde.modules.comptabilite.service.Sql.decOuZero;
import static ong.fodde.modules.comptabilite.service.Sql.jour;
import static ong.fodde.modules.comptabilite.service.Sql.lng;
import static ong.fodde.modules.comptabilite.service.Sql.str;
import static ong.fodde.modules.comptabilite.service.Sql.uuid;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.Compte;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.MouvementLigne;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.MouvementPointable;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.MouvementRequest;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.MouvementsPage;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.OperationReleve;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.OperationReleveRequest;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.Rapprochement;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.VirementRequest;
import ong.fodde.shared.exception.BusinessException;

/**
 * Mouvements de trésorerie, virements entre comptes et rapprochement bancaire mensuel.
 * Rapprochement d'un compte pour un mois : solde comptable = solde comptable du dernier relevé antérieur
 * (ou solde du relevé) + mouvements enregistrés depuis ; écart = solde du relevé − solde comptable.
 * Validation possible seulement si l'écart est nul et tous les mouvements de la période pointés.
 */
@Service
@Transactional
public class TresorerieComptaService {

    static final Set<String> ORIGINES_MANUELLES = Set.of("TRANCHE", "CHARGES_SOCIALES", "FRAIS_BANCAIRES", "AUTRE");
    private static final int TAILLE_MAX = 100;

    private final EntityManager em;
    private final ComptesService comptes;
    private final Pieces pieces;

    public TresorerieComptaService(EntityManager em, ComptesService comptes, Pieces pieces) {
        this.em = em;
        this.pieces = pieces;
        this.comptes = comptes;
    }

    // ── Mouvements ──────────────────────────────────────────────────────────

    /** Filtres facultatifs : compte, période, origine, sens (ENTREE ou SORTIE, hors virements), texte (libellé ou référence). Page à partir de 1. */
    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public MouvementsPage mouvements(UUID compteId, LocalDate du, LocalDate au, String origine, String sens, String texte,
                                     int page, int taille) {
        int t = Math.max(1, Math.min(taille <= 0 ? 20 : taille, TAILLE_MAX));
        int p = Math.max(1, page);
        StringBuilder where = new StringBuilder(" where m.is_deleted = false ");
        if (compteId != null) {
            where.append("and m.compte_id = :compte ");
        }
        if (du != null) {
            where.append("and m.date_mouvement >= :du ");
        }
        if (au != null) {
            where.append("and m.date_mouvement <= :au ");
        }
        if (origine != null && !origine.isBlank()) {
            where.append("and m.origine = :origine ");
        }
        if ("ENTREE".equals(sens)) {
            where.append("and m.entree is not null and coalesce(m.origine, 'AUTRE') <> 'VIREMENT' ");
        } else if ("SORTIE".equals(sens)) {
            where.append("and m.sortie is not null and coalesce(m.origine, 'AUTRE') <> 'VIREMENT' ");
        }
        if (texte != null && !texte.isBlank()) {
            where.append("and (m.libelle ilike :texte or m.reference ilike :texte) ");
        }
        Query total = em.createNativeQuery("select count(*) from mouvements_tresorerie m" + where);
        Query lignes = em.createNativeQuery(
                "select m.id, m.date_mouvement, m.compte_id, c.nom_court, m.libelle, coalesce(m.origine, 'AUTRE'), "
                + "case when m.origine = 'APPEL_FONDS' then a.numero "
                + "  when m.origine = 'VIREMENT' then case when m.sortie is not null then 'vers ' else 'depuis ' end || cl.nom_court "
                + "  else m.reference end, m.entree, m.sortie, "
                + "case when m.statut_rapprochement = 'RAPPROCHE' then 'RAPPROCHE' "
                + "when m.statut_rapprochement in ('ECART', 'PIECE_MANQUANTE') then m.statut_rapprochement "
                + "when m.pointe then 'POINTE' else 'NON_RAPPROCHE' end "
                + "from mouvements_tresorerie m join comptes_tresorerie c on c.id = m.compte_id "
                + "left join appels_fonds a on a.id = m.appel_fonds_id "
                + "left join mouvements_tresorerie ml on ml.id = m.mouvement_lie_id left join comptes_tresorerie cl on cl.id = ml.compte_id"
                + where + "order by m.date_mouvement desc, m.created_at desc limit :lim offset :off");
        for (Query q : List.of(total, lignes)) {
            if (compteId != null) {
                q.setParameter("compte", compteId);
            }
            if (du != null) {
                q.setParameter("du", du);
            }
            if (au != null) {
                q.setParameter("au", au);
            }
            if (origine != null && !origine.isBlank()) {
                q.setParameter("origine", origine);
            }
            if (texte != null && !texte.isBlank()) {
                q.setParameter("texte", "%" + texte.trim() + "%");
            }
        }
        lignes.setParameter("lim", t).setParameter("off", (p - 1) * t);
        List<Object[]> rows = lignes.getResultList();
        return new MouvementsPage(lng(total.getSingleResult()), p, t, rows.stream().map(r -> new MouvementLigne(uuid(r[0]),
                jour(r[1]), uuid(r[2]), str(r[3]), str(r[4]), str(r[5]), str(r[6]), dec(r[7]), dec(r[8]), str(r[9]))).toList());
    }

    /** Mouvement saisi à la main (tranche reçue, charges sociales, frais bancaires, autre). */
    public UUID creerMouvement(MouvementRequest req, User user) {
        if (req == null || req.compteId() == null) {
            throw new BusinessException("Choisissez le compte");
        }
        if (req.libelle() == null || req.libelle().isBlank()) {
            throw new BusinessException("Le libellé est obligatoire");
        }
        if (req.montant() == null || req.montant().signum() <= 0) {
            throw new BusinessException("Le montant doit être positif");
        }
        if (!"ENTREE".equals(req.sens()) && !"SORTIE".equals(req.sens())) {
            throw new BusinessException("Indiquez s'il s'agit d'une entrée ou d'une sortie");
        }
        String origine = req.origine() == null || req.origine().isBlank() ? "AUTRE" : req.origine();
        if (!ORIGINES_MANUELLES.contains(origine)) {
            throw new BusinessException("Origine invalide");
        }
        LocalDate date = req.date() == null ? LocalDate.now() : req.date();
        Compte c = comptes.compte(req.compteId());
        boolean sortie = "SORTIE".equals(req.sens());
        if (sortie && c.disponible() != null && c.disponible().compareTo(req.montant()) < 0) {
            throw new BusinessException("Solde insuffisant sur " + c.nom());
        }
        comptes.verifierNonRapproche(req.compteId(), date);
        return inserer(req.compteId(), date, req.libelle().trim(), req.projetId(), sortie ? null : req.montant(),
                sortie ? req.montant() : null, origine, vide(req.reference()), vide(req.motif()), user);
    }

    /**
     * Virement interne : deux mouvements liés (sortie du compte débité, entrée du compte crédité). Contrôles :
     * comptes différents, solde suffisant, plafond de la caisse.
     */
    public UUID virement(VirementRequest req, MultipartFile ordre, User user) {
        if (req == null || req.debitId() == null || req.creditId() == null) {
            throw new BusinessException("Choisissez les deux comptes");
        }
        if (req.debitId().equals(req.creditId())) {
            throw new BusinessException("Les deux comptes doivent être différents");
        }
        if (req.montant() == null || req.montant().signum() <= 0) {
            throw new BusinessException("Le montant doit être positif");
        }
        Compte debit = comptes.compte(req.debitId());
        Compte credit = comptes.compte(req.creditId());
        verifierVirement(debit, credit, req.montant());
        LocalDate date = req.date() == null ? LocalDate.now() : req.date();
        comptes.verifierNonRapproche(debit.id(), date);
        comptes.verifierNonRapproche(credit.id(), date);
        String motif = vide(req.motif());
        String ref = vide(req.reference());
        UUID sortie = inserer(debit.id(), date, "Virement vers " + credit.nom() + (motif == null ? "" : " · " + motif), null,
                null, req.montant(), "VIREMENT", ref, motif, user);
        UUID entree = inserer(credit.id(), date, "Virement depuis " + debit.nom() + (motif == null ? "" : " · " + motif), null,
                req.montant(), null, "VIREMENT", ref, motif, user);
        lier(sortie, entree);
        lier(entree, sortie);
        Pieces.Depot depot = pieces.deposer("virements/" + sortie, ordre);
        if (depot != null) {
            em.createNativeQuery("update mouvements_tresorerie set piece_chemin = :c, piece_nom = :n where id in (:a, :b)")
                    .setParameter("c", depot.chemin()).setParameter("n", depot.nom())
                    .setParameter("a", sortie).setParameter("b", entree).executeUpdate();
        }
        return sortie;
    }

    private void lier(UUID id, UUID lie) {
        em.createNativeQuery("update mouvements_tresorerie set mouvement_lie_id = :l where id = :id")
                .setParameter("l", lie).setParameter("id", id).executeUpdate();
    }

    /** Contrôles d'un virement, sans base de données (testés à part). */
    static void verifierVirement(Compte debit, Compte credit, BigDecimal montant) {
        if (debit.disponible() == null || debit.disponible().compareTo(montant) < 0) {
            throw new BusinessException("Solde insuffisant sur " + debit.nom());
        }
        if ("CAISSE".equals(credit.type()) && credit.plafond() != null
                && decOuZero(credit.disponible()).add(montant).compareTo(credit.plafond()) > 0) {
            throw new BusinessException("Le plafond de la caisse serait dépassé");
        }
    }

    private UUID inserer(UUID compte, LocalDate date, String libelle, UUID projet, BigDecimal entree, BigDecimal sortie,
                         String origine, String reference, String motif, User user) {
        UUID id = UUID.randomUUID();
        em.createNativeQuery("insert into mouvements_tresorerie (id, compte_id, date_mouvement, libelle, projet_id, entree, sortie, "
                + "origine, reference, motif, created_by) values (:id, :c, :d, :l, :p, :e, :s, :o, :r, :m, :u)")
                .setParameter("id", id).setParameter("c", compte).setParameter("d", date)
                .setParameter("l", DecaissementService.tronquer(libelle, 250)).setParameter("p", projet)
                .setParameter("e", entree).setParameter("s", sortie).setParameter("o", origine)
                .setParameter("r", reference).setParameter("m", motif == null ? null : DecaissementService.tronquer(motif, 250))
                .setParameter("u", user.getId()).executeUpdate();
        comptes.reporterSurReleves(compte, date, decOuZero(entree).subtract(decOuZero(sortie)));
        return id;
    }


    // ── Rapprochement ───────────────────────────────────────────────────────

    static YearMonth mois(String mois) {
        try {
            return YearMonth.parse(mois);
        } catch (DateTimeParseException | NullPointerException e) {
            throw new BusinessException("Mois invalide (AAAA-MM)");
        }
    }

    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public Rapprochement rapprochement(UUID compteId, String moisTexte) {
        comptes.compte(compteId);
        YearMonth ym = mois(moisTexte);
        LocalDate fin = ym.atEndOfMonth();
        Periode p = periode(compteId, ym);
        Object[] releve = releve(compteId, fin);
        UUID releveId = releve == null ? null : uuid(releve[0]);
        BigDecimal soldeReleve = releve == null ? null : dec(releve[1]);
        boolean valide = releve != null && bool(releve[2]);

        List<Object[]> rows = em.createNativeQuery("select m.id, m.date_mouvement, m.libelle, coalesce(m.origine, 'AUTRE'), m.entree, m.sortie, "
                + "m.pointe or m.statut_rapprochement = 'RAPPROCHE' from mouvements_tresorerie m where m.compte_id = :c and m.is_deleted = false "
                + "and m.date_mouvement > :debut and m.date_mouvement <= :fin order by m.date_mouvement, m.created_at")
                .setParameter("c", compteId).setParameter("debut", p.depuis()).setParameter("fin", fin).getResultList();
        List<MouvementPointable> mouvements = rows.stream().map(r -> new MouvementPointable(uuid(r[0]), jour(r[1]), str(r[2]),
                str(r[3]), dec(r[4]), dec(r[5]), bool(r[6]))).toList();
        BigDecimal soldeComptable = p.ouverture().add(mouvements.stream()
                .map(m -> decOuZero(m.entree()).subtract(decOuZero(m.sortie()))).reduce(BigDecimal.ZERO, BigDecimal::add));
        if (valide) {
            // Rapprochement validé : solde figé, égal au relevé.
            soldeComptable = releve[3] == null ? soldeReleve : dec(releve[3]);
        }
        BigDecimal ecart = soldeReleve == null ? null : soldeReleve.subtract(soldeComptable);
        int pointes = (int) mouvements.stream().filter(MouvementPointable::pointe).count();

        List<OperationReleve> surReleve = new ArrayList<>();
        if (releveId != null) {
            List<Object[]> ops = em.createNativeQuery("select id, libelle, date_operation, montant, sens, mouvement_id is not null "
                    + "from releve_operations where releve_id = :r order by date_operation, created_at").setParameter("r", releveId).getResultList();
            ops.forEach(o -> surReleve.add(new OperationReleve(uuid(o[0]), str(o[1]), jour(o[2]), dec(o[3]), str(o[4]), bool(o[5]))));
        }
        Object dernier = em.createNativeQuery("select max(date_releve) from releves_tresorerie where compte_id = :c and rapproche")
                .setParameter("c", compteId).getSingleResult();
        boolean peutValider = !valide && releveId != null && ecart != null && ecart.signum() == 0 && pointes == mouvements.size()
                && surReleve.stream().allMatch(OperationReleve::enregistree);
        return new Rapprochement(compteId, ym.toString(), fin, releveId, soldeReleve, soldeComptable, ecart, mouvements, pointes,
                surReleve, jour(dernier), valide, peutValider);
    }

    /** Point de départ : dernier relevé avant le mois (solde comptable, sinon solde du relevé) ; à défaut, zéro. */
    private record Periode(LocalDate depuis, BigDecimal ouverture) {
    }

    @SuppressWarnings("unchecked")
    private Periode periode(UUID compteId, YearMonth ym) {
        List<Object[]> r = em.createNativeQuery("select date_releve, coalesce(solde_comptable, solde) from releves_tresorerie "
                + "where compte_id = :c and date_releve < :debut order by date_releve desc, created_at desc limit 1")
                .setParameter("c", compteId).setParameter("debut", ym.atDay(1)).getResultList();
        return r.isEmpty() ? new Periode(LocalDate.of(1900, 1, 1), BigDecimal.ZERO) : new Periode(jour(r.get(0)[0]), dec(r.get(0)[1]));
    }

    /** id, solde, rapproche, solde comptable du relevé de fin de mois. */
    @SuppressWarnings("unchecked")
    private Object[] releve(UUID compteId, LocalDate fin) {
        List<Object[]> r = em.createNativeQuery("select id, solde, rapproche, solde_comptable from releves_tresorerie where compte_id = :c and date_releve = :f "
                + "order by created_at desc limit 1").setParameter("c", compteId).setParameter("f", fin).getResultList();
        return r.isEmpty() ? null : r.get(0);
    }

    private UUID releveOuvert(UUID compteId, YearMonth ym) {
        Object[] r = releve(compteId, ym.atEndOfMonth());
        if (r == null) {
            throw new BusinessException("Saisissez d'abord le solde du relevé");
        }
        if (bool(r[2])) {
            throw new BusinessException("Ce rapprochement est déjà validé");
        }
        return uuid(r[0]);
    }

    /** Solde lu sur le relevé de fin de mois (crée le relevé s'il n'existe pas). */
    public Rapprochement saisirSolde(UUID compteId, String moisTexte, BigDecimal solde) {
        if (solde == null) {
            throw new BusinessException("Indiquez le solde du relevé");
        }
        comptes.compte(compteId);
        YearMonth ym = mois(moisTexte);
        Object[] r = releve(compteId, ym.atEndOfMonth());
        if (r == null) {
            em.createNativeQuery("insert into releves_tresorerie (id, compte_id, date_releve, solde, rapproche) "
                    + "values (gen_random_uuid(), :c, :d, :s, false)")
                    .setParameter("c", compteId).setParameter("d", ym.atEndOfMonth()).setParameter("s", solde).executeUpdate();
        } else if (bool(r[2])) {
            throw new BusinessException("Ce rapprochement est déjà validé");
        } else {
            em.createNativeQuery("update releves_tresorerie set solde = :s where id = :id")
                    .setParameter("s", solde).setParameter("id", uuid(r[0])).executeUpdate();
        }
        return majSoldeComptable(compteId, moisTexte);
    }

    public Rapprochement pointer(UUID compteId, String moisTexte, UUID mouvementId, boolean pointe) {
        YearMonth ym = mois(moisTexte);
        releveOuvert(compteId, ym);
        Periode p = periode(compteId, ym);
        int n = em.createNativeQuery("update mouvements_tresorerie set pointe = :p, updated_at = now() where id = :id and compte_id = :c "
                + "and is_deleted = false and statut_rapprochement <> 'RAPPROCHE' and date_mouvement > :debut and date_mouvement <= :fin")
                .setParameter("p", pointe).setParameter("id", mouvementId).setParameter("c", compteId)
                .setParameter("debut", p.depuis()).setParameter("fin", ym.atEndOfMonth()).executeUpdate();
        if (n == 0) {
            throw new BusinessException("Mouvement introuvable dans cette période");
        }
        return rapprochement(compteId, moisTexte);
    }

    /** Opération lue sur le relevé et absente de la plateforme. */
    public Rapprochement ajouterOperation(OperationReleveRequest req) {
        if (req == null || req.libelle() == null || req.libelle().isBlank()) {
            throw new BusinessException("Le libellé est obligatoire");
        }
        if (req.montant() == null || req.montant().signum() <= 0) {
            throw new BusinessException("Le montant doit être positif");
        }
        if (!"ENTREE".equals(req.sens()) && !"SORTIE".equals(req.sens())) {
            throw new BusinessException("Indiquez le sens de l'opération");
        }
        YearMonth ym = mois(req.mois());
        UUID releveId = releveOuvert(req.compteId(), ym);
        LocalDate date = req.date() == null ? ym.atEndOfMonth() : req.date();
        if (!YearMonth.from(date).equals(ym)) {
            throw new BusinessException("La date doit être dans le mois du relevé");
        }
        em.createNativeQuery("insert into releve_operations (id, releve_id, libelle, date_operation, montant, sens) "
                + "values (gen_random_uuid(), :r, :l, :d, :m, :s)").setParameter("r", releveId).setParameter("l", req.libelle().trim())
                .setParameter("d", date).setParameter("m", req.montant()).setParameter("s", req.sens()).executeUpdate();
        return rapprochement(req.compteId(), req.mois());
    }

    /** « Enregistrer » : crée le mouvement correspondant, déjà pointé. */
    @SuppressWarnings("unchecked")
    public Rapprochement enregistrerOperation(UUID operationId, String origine, User user) {
        List<Object[]> r = em.createNativeQuery("select o.libelle, o.date_operation, o.montant, o.sens, o.mouvement_id, rt.compte_id, rt.rapproche, "
                + "rt.id from releve_operations o join releves_tresorerie rt on rt.id = o.releve_id where o.id = :id")
                .setParameter("id", operationId).getResultList();
        if (r.isEmpty()) {
            throw new BusinessException("Opération introuvable");
        }
        Object[] o = r.get(0);
        if (o[4] != null) {
            throw new BusinessException("Cette opération est déjà enregistrée");
        }
        if (bool(o[6])) {
            throw new BusinessException("Ce rapprochement est déjà validé");
        }
        boolean sortie = "SORTIE".equals(str(o[3]));
        String orig = origine == null || origine.isBlank() ? (sortie ? "FRAIS_BANCAIRES" : "AUTRE") : origine;
        if (!ORIGINES_MANUELLES.contains(orig)) {
            throw new BusinessException("Origine invalide");
        }
        UUID compte = uuid(o[5]);
        UUID mvt = inserer(compte, jour(o[1]), str(o[0]), null, sortie ? null : dec(o[2]), sortie ? dec(o[2]) : null, orig, null, null, user);
        em.createNativeQuery("update mouvements_tresorerie set pointe = true, releve_id = :r where id = :m")
                .setParameter("r", uuid(o[7])).setParameter("m", mvt).executeUpdate();
        em.createNativeQuery("update releve_operations set mouvement_id = :m where id = :id")
                .setParameter("m", mvt).setParameter("id", operationId).executeUpdate();
        return majSoldeComptable(compte, YearMonth.from(jour(o[1])).toString());
    }

    /** Valide le rapprochement : relevé rapproché, mouvements de la période rapprochés. */
    public Rapprochement valider(UUID compteId, String moisTexte, User user) {
        Rapprochement r = rapprochement(compteId, moisTexte);
        if (r.valide()) {
            throw new BusinessException("Ce rapprochement est déjà validé");
        }
        if (!r.peutValider()) {
            throw new BusinessException("L'écart doit être nul et tous les mouvements pointés");
        }
        em.createNativeQuery("update releves_tresorerie set rapproche = true, rapproche_par = :u, date_rapprochement = current_date, "
                + "solde_comptable = :sc where id = :id").setParameter("u", user.getId()).setParameter("sc", r.soldeComptable())
                .setParameter("id", r.releveId()).executeUpdate();
        List<UUID> ids = r.mouvements().stream().map(MouvementPointable::id).toList();
        if (!ids.isEmpty()) {
            em.createNativeQuery("update mouvements_tresorerie set statut_rapprochement = 'RAPPROCHE', pointe = true, releve_id = :r, "
                    + "updated_at = now() where id in (:ids)").setParameter("r", r.releveId()).setParameter("ids", ids).executeUpdate();
        }
        return rapprochement(compteId, moisTexte);
    }

    /** Garde le solde comptable du relevé à jour (pastilles d'écart de la RAF). */
    private Rapprochement majSoldeComptable(UUID compteId, String moisTexte) {
        Rapprochement r = rapprochement(compteId, moisTexte);
        if (r.releveId() != null && !r.valide()) {
            em.createNativeQuery("update releves_tresorerie set solde_comptable = :sc where id = :id")
                    .setParameter("sc", r.soldeComptable()).setParameter("id", r.releveId()).executeUpdate();
        }
        return r;
    }

    private static String vide(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
