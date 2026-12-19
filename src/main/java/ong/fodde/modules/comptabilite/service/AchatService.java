package ong.fodde.modules.comptabilite.service;

import static ong.fodde.modules.comptabilite.service.Sql.bool;
import static ong.fodde.modules.comptabilite.service.Sql.dec;
import static ong.fodde.modules.comptabilite.service.Sql.entier;
import static ong.fodde.modules.comptabilite.service.Sql.instant;
import static ong.fodde.modules.comptabilite.service.Sql.jour;
import static ong.fodde.modules.comptabilite.service.Sql.nomUser;
import static ong.fodde.modules.comptabilite.service.Sql.str;
import static ong.fodde.modules.comptabilite.service.Sql.uuid;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import jakarta.persistence.EntityManager;
import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.circuits.dto.CircuitDtos.LigneAValider;
import ong.fodde.modules.circuits.entity.TypeCircuit;
import ong.fodde.modules.circuits.service.CircuitValidationService;
import ong.fodde.modules.circuits.service.CircuitValidationService.Avancement;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.Article;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.ArticleRequest;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.BonFiche;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.BonResume;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.CreerBonRequest;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.CreerProformaRequest;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.Etape;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.Fournisseur;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.Offre;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.PrixRequest;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.ProformaFiche;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.ProformaResume;
import ong.fodde.shared.exception.BusinessException;

/**
 * Achats du comptable : demandes de pro forma (fournisseurs consultés, offres reçues, choix motivé si
 * l'offre retenue n'est pas la moins disante) puis bons de commande. Un bon passe par le circuit ACHAT,
 * phase BON_COMMANDE (RAF puis Directeur exécutif), avant d'être émis ; puis livré, facturé (il devient une
 * demande validée à intégrer dans un appel de fonds, origine FACTURE) et payé.
 */
@Service
@Transactional
public class AchatService {

    static final Set<String> STATUTS_PF = Set.of("A_ENVOYER", "EN_COURS", "A_COMPARER", "BC_EMIS");
    static final Set<String> STATUTS_BC = Set.of("EN_VALIDATION", "EMIS", "LIVRE", "FACTURE", "PAYE");

    private final EntityManager em;
    private final CircuitValidationService circuit;
    private final Pieces pieces;
    private final ComptesService comptes;

    public AchatService(EntityManager em, CircuitValidationService circuit, Pieces pieces, ComptesService comptes) {
        this.em = em;
        this.circuit = circuit;
        this.pieces = pieces;
        this.comptes = comptes;
    }

    // ── Fournisseurs ────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public List<Fournisseur> fournisseurs() {
        List<Object[]> r = em.createNativeQuery("select id, nom, adresse, telephone from fournisseurs where is_deleted = false order by nom")
                .getResultList();
        return r.stream().map(x -> new Fournisseur(uuid(x[0]), str(x[1]), str(x[2]), str(x[3]))).toList();
    }

    public UUID creerFournisseur(Fournisseur f) {
        if (f == null || f.nom() == null || f.nom().isBlank()) {
            throw new BusinessException("Le nom du fournisseur est obligatoire");
        }
        UUID id = UUID.randomUUID();
        em.createNativeQuery("insert into fournisseurs (id, nom, adresse, telephone) values (:id, :n, :a, :t)")
                .setParameter("id", id).setParameter("n", f.nom().trim()).setParameter("a", vide(f.adresse()))
                .setParameter("t", vide(f.telephone())).executeUpdate();
        return id;
    }

    // ── Pro forma ───────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public List<ProformaResume> proformas() {
        List<Object[]> r = em.createNativeQuery(
                "select pf.id, pf.numero, pf.objet, " + nomUser("u") + ", coalesce(p.nom_court, p.titre), " + ComptesService.IMPUTATION + ", "
                + "(select count(*) from proforma_offres o where o.proforma_id = pf.id and o.date_reception is not null), "
                + "(select count(*) from proforma_offres o where o.proforma_id = pf.id), pf.date_limite, pf.statut, "
                + "(select bc.numero from bons_commande bc where bc.proforma_id = pf.id and bc.is_deleted = false order by bc.created_at desc limit 1) "
                + "from demandes_proforma pf left join users u on u.id = pf.demandeur_id left join projets p on p.id = pf.projet_id"
                + ComptesService.joinImputation("pf.ligne_budget_id")
                + "where pf.is_deleted = false order by pf.numero desc").getResultList();
        return r.stream().map(x -> new ProformaResume(uuid(x[0]), str(x[1]), str(x[2]), str(x[3]), str(x[4]), str(x[5]),
                entier(x[6]), entier(x[7]), jour(x[8]), str(x[9]), str(x[10]))).toList();
    }

    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public ProformaFiche proforma(UUID id) {
        List<Object[]> r = em.createNativeQuery(
                "select pf.id, pf.numero, pf.objet, pf.projet_id, coalesce(p.nom_court, p.titre), pf.ligne_budget_id, "
                + ComptesService.IMPUTATION + ", " + nomUser("u") + ", pf.date_limite, pf.statut, pf.motif_choix, "
                + "(select bc.id from bons_commande bc where bc.proforma_id = pf.id and bc.is_deleted = false order by bc.created_at desc limit 1), "
                + "(select bc.numero from bons_commande bc where bc.proforma_id = pf.id and bc.is_deleted = false order by bc.created_at desc limit 1), "
                // Dernier bon renvoyé par un valideur : son motif.
                + "(select e.motif from bons_commande bc join etape_demande e on e.type_demande = 'ACHAT' and e.demande_id = bc.id "
                + "and e.statut = 'RENVOYEE' where bc.proforma_id = pf.id order by e.decide_le desc nulls last limit 1) "
                + "from demandes_proforma pf left join users u on u.id = pf.demandeur_id left join projets p on p.id = pf.projet_id"
                + ComptesService.joinImputation("pf.ligne_budget_id")
                + "where pf.id = :id and pf.is_deleted = false").setParameter("id", id).getResultList();
        if (r.isEmpty()) {
            throw new BusinessException("Demande de pro forma introuvable");
        }
        Object[] x = r.get(0);
        List<Object[]> arts = em.createNativeQuery("select ordre, designation, unite, quantite from proforma_articles "
                + "where proforma_id = :id order by ordre").setParameter("id", id).getResultList();
        List<Article> articles = arts.stream().map(a -> new Article(entier(a[0]), str(a[1]), str(a[2]), dec(a[3]), null, null)).toList();
        List<Offre> offres = offres(id);
        return new ProformaFiche(uuid(x[0]), str(x[1]), str(x[2]), uuid(x[3]), str(x[4]), uuid(x[5]), str(x[6]), str(x[7]),
                jour(x[8]), offres.size(), str(x[9]), str(x[10]), articles, offres, uuid(x[11]), str(x[12]), x[11] == null ? str(x[13]) : null);
    }

    @SuppressWarnings("unchecked")
    private List<Offre> offres(UUID proformaId) {
        List<Object[]> r = em.createNativeQuery(
                "select o.id, o.fournisseur_id, f.nom, f.adresse, o.date_reception, o.montant_ttc, o.delai_jours, o.piece_nom, o.retenue "
                + "from proforma_offres o join fournisseurs f on f.id = o.fournisseur_id where o.proforma_id = :id "
                + "order by o.montant_ttc nulls last, f.nom").setParameter("id", proformaId).getResultList();
        UUID moinsDisant = r.stream().filter(x -> x[4] != null && x[5] != null)
                .min(Comparator.comparing(x -> dec(x[5]))).map(x -> uuid(x[0])).orElse(null);
        return r.stream().map(x -> new Offre(uuid(x[0]), uuid(x[1]), str(x[2]), str(x[3]), jour(x[4]), dec(x[5]),
                x[6] == null ? null : entier(x[6]), str(x[7]), bool(x[8]), uuid(x[0]).equals(moinsDisant))).toList();
    }

    public UUID creerProforma(CreerProformaRequest req, User user) {
        if (req == null || req.objet() == null || req.objet().isBlank()) {
            throw new BusinessException("L'objet est obligatoire");
        }
        if (req.projetId() == null || req.ligneBudgetId() == null) {
            throw new BusinessException("Le projet et la ligne budgétaire sont obligatoires");
        }
        List<ArticleRequest> articles = req.articles() == null ? List.of() : req.articles().stream()
                .filter(a -> a != null && a.designation() != null && !a.designation().isBlank()).toList();
        if (articles.isEmpty()) {
            throw new BusinessException("Ajoutez au moins un article");
        }
        if (articles.stream().anyMatch(a -> a.quantite() == null || a.quantite().signum() <= 0)) {
            throw new BusinessException("Chaque article doit avoir une quantité");
        }
        verifierLigne(req.projetId(), req.ligneBudgetId());
        UUID id = UUID.randomUUID();
        em.createNativeQuery("insert into demandes_proforma (id, numero, objet, demandeur_id, projet_id, ligne_budget_id, acquisition_id, "
                + "date_limite, statut, created_by) values (:id, :n, :o, :u, :p, :lb, :acq, :lim, 'A_ENVOYER', :u)")
                .setParameter("id", id).setParameter("n", numero("demandes_proforma", "PF"))
                .setParameter("o", req.objet().trim()).setParameter("u", user.getId()).setParameter("p", req.projetId())
                .setParameter("lb", req.ligneBudgetId()).setParameter("acq", req.acquisitionId())
                .setParameter("lim", req.dateLimite()).executeUpdate();
        int ordre = 1;
        for (ArticleRequest a : articles) {
            em.createNativeQuery("insert into proforma_articles (id, proforma_id, ordre, designation, unite, quantite) "
                    + "values (gen_random_uuid(), :p, :o, :d, :u, :q)")
                    .setParameter("p", id).setParameter("o", ordre++).setParameter("d", a.designation().trim())
                    .setParameter("u", vide(a.unite())).setParameter("q", a.quantite()).executeUpdate();
        }
        if (req.fournisseurs() != null) {
            req.fournisseurs().stream().distinct().forEach(f -> consulter(id, f));
        }
        return id;
    }

    /** Ajoute un fournisseur consulté (offre attendue). */
    public void consulter(UUID proformaId, UUID fournisseurId) {
        String statut = statutProforma(proformaId);
        if ("BC_EMIS".equals(statut)) {
            throw new BusinessException("Le bon de commande est déjà émis");
        }
        if (fournisseurId == null) {
            throw new BusinessException("Choisissez un fournisseur");
        }
        em.createNativeQuery("insert into proforma_offres (id, proforma_id, fournisseur_id, retenue) "
                + "select gen_random_uuid(), :p, :f, false where exists (select 1 from fournisseurs where id = :f and is_deleted = false) "
                + "on conflict do nothing").setParameter("p", proformaId).setParameter("f", fournisseurId).executeUpdate();
        if ("A_COMPARER".equals(statut)) {
            changerStatutProforma(proformaId, "EN_COURS");
        }
    }

    /** Demande envoyée aux fournisseurs consultés. */
    public void envoyer(UUID proformaId) {
        if (!"A_ENVOYER".equals(statutProforma(proformaId))) {
            throw new BusinessException("Cette demande est déjà envoyée");
        }
        if (offres(proformaId).isEmpty()) {
            throw new BusinessException("Ajoutez au moins un fournisseur consulté");
        }
        changerStatutProforma(proformaId, "EN_COURS");
    }

    /** Offre reçue : montant TTC, délai, date et pièce. Toutes reçues → À comparer. */
    public void recevoirOffre(UUID proformaId, UUID offreId, BigDecimal montant, Integer delaiJours, LocalDate date,
                              MultipartFile piece) {
        String statut = statutProforma(proformaId);
        if ("BC_EMIS".equals(statut)) {
            throw new BusinessException("Le bon de commande est déjà émis");
        }
        if (montant == null || montant.signum() <= 0) {
            throw new BusinessException("Le montant de l'offre est obligatoire");
        }
        Pieces.Depot depot = pieces.deposer("proformas/" + proformaId, piece);
        int n = em.createNativeQuery("update proforma_offres set montant_ttc = :m, delai_jours = :d, date_reception = :r, "
                + "piece_chemin = coalesce(:pc, piece_chemin), piece_nom = coalesce(:pn, piece_nom) where id = :o and proforma_id = :p")
                .setParameter("m", montant).setParameter("d", delaiJours).setParameter("r", date == null ? LocalDate.now() : date)
                .setParameter("pc", depot == null ? null : depot.chemin()).setParameter("pn", depot == null ? null : depot.nom())
                .setParameter("o", offreId).setParameter("p", proformaId).executeUpdate();
        if (n == 0) {
            throw new BusinessException("Offre introuvable");
        }
        boolean toutes = offres(proformaId).stream().allMatch(o -> o.recueLe() != null);
        changerStatutProforma(proformaId, toutes ? "A_COMPARER" : "EN_COURS");
    }

    /** Retient une offre reçue ; motif obligatoire si ce n'est pas la moins disante. */
    public void retenir(UUID proformaId, UUID offreId, String motif) {
        if ("BC_EMIS".equals(statutProforma(proformaId))) {
            throw new BusinessException("Le bon de commande est déjà émis");
        }
        List<Offre> offres = offres(proformaId);
        Offre choisie = offres.stream().filter(o -> o.id().equals(offreId)).findFirst()
                .orElseThrow(() -> new BusinessException("Offre introuvable"));
        if (choisie.recueLe() == null) {
            throw new BusinessException("Cette offre n'est pas encore reçue");
        }
        if (!choisie.moinsDisant() && (motif == null || motif.isBlank())) {
            throw new BusinessException("Motif obligatoire : l'offre retenue n'est pas la moins disante");
        }
        // Deux temps : une seule offre retenue par demande (index unique).
        em.createNativeQuery("update proforma_offres set retenue = false where proforma_id = :p and retenue")
                .setParameter("p", proformaId).executeUpdate();
        em.createNativeQuery("update proforma_offres set retenue = true where id = :o")
                .setParameter("o", offreId).executeUpdate();
        em.createNativeQuery("update demandes_proforma set motif_choix = :m, updated_at = now() where id = :p")
                .setParameter("m", choisie.moinsDisant() ? vide(motif) : motif.trim()).setParameter("p", proformaId).executeUpdate();
    }

    /**
     * Crée le bon de commande depuis l'offre retenue (prix unitaires par article), le met en circuit
     * (RAF puis Directeur exécutif) et passe la pro forma en BC_EMIS.
     */
    @SuppressWarnings("unchecked")
    public UUID creerBon(UUID proformaId, CreerBonRequest req, User user) {
        ProformaFiche pf = proforma(proformaId);
        if (pf.bonCommandeId() != null) {
            throw new BusinessException("Un bon de commande existe déjà pour cette demande");
        }
        Offre retenue = pf.offres().stream().filter(Offre::retenue).findFirst()
                .orElseThrow(() -> new BusinessException("Retenez d'abord une offre"));
        if (!retenue.moinsDisant() && (pf.motifChoix() == null || pf.motifChoix().isBlank())) {
            throw new BusinessException("Motif obligatoire : l'offre retenue n'est pas la moins disante");
        }
        Map<Integer, BigDecimal> prix = new HashMap<>();
        if (req != null && req.prix() != null) {
            for (PrixRequest p : req.prix()) {
                if (p != null && p.prixUnitaire() != null) {
                    prix.put(p.ordre(), p.prixUnitaire());
                }
            }
        }
        if (pf.articles().stream().anyMatch(a -> prix.get(a.ordre()) == null || prix.get(a.ordre()).signum() < 0)) {
            throw new BusinessException("Indiquez le prix unitaire de chaque article");
        }
        BigDecimal total = pf.articles().stream().map(a -> a.quantite().multiply(prix.get(a.ordre())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total.signum() <= 0) {
            throw new BusinessException("Le total du bon de commande doit être positif");
        }
        if (retenue.montant() != null && total.compareTo(retenue.montant()) > 0) {
            throw new BusinessException("Le total du bon de commande dépasse l'offre retenue");
        }
        UUID compteId = req == null || req.compteId() == null ? compteDeLigne(pf.ligneBudgetId()) : req.compteId();
        UUID id = UUID.randomUUID();
        em.createNativeQuery("insert into bons_commande (id, numero, reference_bailleur, fournisseur_id, proforma_id, offre_id, projet_id, "
                + "ligne_budget_id, compte_id, total_ttc, date_livraison_prevue, lieu_livraison, modalites_paiement, statut, created_by) "
                + "values (:id, :n, :rb, :f, :pf, :o, :p, :lb, :c, :t, :dl, :ll, :mp, 'EN_VALIDATION', :u)")
                .setParameter("id", id).setParameter("n", numero("bons_commande", "BC"))
                .setParameter("rb", req == null ? null : vide(req.referenceBailleur())).setParameter("f", retenue.fournisseurId())
                .setParameter("pf", proformaId).setParameter("o", retenue.id()).setParameter("p", pf.projetId())
                .setParameter("lb", pf.ligneBudgetId()).setParameter("c", compteId).setParameter("t", total)
                .setParameter("dl", req == null ? null : req.dateLivraison()).setParameter("ll", req == null ? null : vide(req.lieuLivraison()))
                .setParameter("mp", req == null ? null : vide(req.modalitesPaiement())).setParameter("u", user.getId()).executeUpdate();
        for (Article a : pf.articles()) {
            em.createNativeQuery("insert into bon_commande_articles (id, bon_commande_id, ordre, designation, unite, quantite, prix_unitaire) "
                    + "values (gen_random_uuid(), :b, :o, :d, :u, :q, :pu)")
                    .setParameter("b", id).setParameter("o", a.ordre()).setParameter("d", a.designation()).setParameter("u", a.unite())
                    .setParameter("q", a.quantite()).setParameter("pu", prix.get(a.ordre())).executeUpdate();
        }
        changerStatutProforma(proformaId, "BC_EMIS");
        circuit.ouvrir(TypeCircuit.ACHAT, id, user, "BON_COMMANDE");
        return id;
    }

    private UUID compteDeLigne(UUID ligneBudgetId) {
        List<?> r = em.createNativeQuery("select " + ComptesService.COMPTE_DE_LIGNE + " from lignes_budget_projet lb "
                + "left join financements f on f.id = lb.financement_id where lb.id = :lb").setParameter("lb", ligneBudgetId).getResultList();
        return r.isEmpty() ? null : uuid(r.get(0));
    }

    private void verifierLigne(UUID projetId, UUID ligneBudgetId) {
        List<?> r = em.createNativeQuery("select 1 from lignes_budget_projet where id = :lb and projet_id = :p")
                .setParameter("lb", ligneBudgetId).setParameter("p", projetId).getResultList();
        if (r.isEmpty()) {
            throw new BusinessException("Cette ligne budgétaire n'appartient pas au projet");
        }
    }

    private String statutProforma(UUID id) {
        List<?> r = em.createNativeQuery("select statut from demandes_proforma where id = :id and is_deleted = false")
                .setParameter("id", id).getResultList();
        if (r.isEmpty()) {
            throw new BusinessException("Demande de pro forma introuvable");
        }
        return str(r.get(0));
    }

    private void changerStatutProforma(UUID id, String statut) {
        em.createNativeQuery("update demandes_proforma set statut = :s, updated_at = now() where id = :id")
                .setParameter("s", statut).setParameter("id", id).executeUpdate();
    }

    /** PF-2026-017 : suivant de l'année en cours. */
    private String numero(String table, String prefixe) {
        String debut = prefixe + "-" + LocalDate.now().getYear() + "-";
        int n = entier(em.createNativeQuery("select coalesce(max(cast(substring(numero from " + (debut.length() + 1)
                + ") as integer)), 0) + 1 from " + table + " where numero like :d and substring(numero from "
                + (debut.length() + 1) + ") ~ '^[0-9]+$'").setParameter("d", debut + "%").getSingleResult());
        return debut + String.format("%03d", n);
    }

    // ── Bons de commande ────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public List<BonResume> bons(LocalDate aujourdhui) {
        List<Object[]> r = em.createNativeQuery(
                "select bc.id, bc.numero, fo.nom, coalesce(p.nom_court, p.titre), " + ComptesService.IMPUTATION + ", bc.total_ttc, "
                + "bc.date_livraison_prevue, bc.statut from bons_commande bc join fournisseurs fo on fo.id = bc.fournisseur_id "
                + "left join projets p on p.id = bc.projet_id" + ComptesService.joinImputation("bc.ligne_budget_id")
                + "where bc.is_deleted = false order by bc.numero desc").getResultList();
        return r.stream().map(x -> {
            LocalDate prevue = jour(x[6]);
            String statut = str(x[7]);
            return new BonResume(uuid(x[0]), str(x[1]), str(x[2]), str(x[3]), str(x[4]), dec(x[5]), prevue,
                    enRetard(statut, prevue, aujourdhui), statut);
        }).toList();
    }

    static boolean enRetard(String statut, LocalDate prevue, LocalDate aujourdhui) {
        return prevue != null && prevue.isBefore(aujourdhui) && ("EMIS".equals(statut) || "EN_VALIDATION".equals(statut));
    }

    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public BonFiche bon(UUID id) {
        List<Object[]> r = em.createNativeQuery(
                "select bc.id, bc.numero, bc.projet_id, coalesce(p.nom_court, p.titre), " + ComptesService.IMPUTATION + ", "
                + "bc.fournisseur_id, fo.nom, fo.adresse, bc.proforma_id, pf.numero, bc.reference_bailleur, bc.date_emission, "
                + nomUser("s") + ", bc.date_livraison_prevue, bc.lieu_livraison, bc.date_livraison, bc.modalites_paiement, bc.statut, "
                + "bc.total_ttc, bc.facture_numero, bc.facture_date, bc.bon_livraison_chemin is not null, bc.bon_signe_chemin is not null, "
                + "bc.compte_id, c.nom_court, bc.created_at, bc.facture_chemin is not null, fo.telephone, fo.rc, fo.ninea "
                + "from bons_commande bc join fournisseurs fo on fo.id = bc.fournisseur_id left join projets p on p.id = bc.projet_id "
                + "left join demandes_proforma pf on pf.id = bc.proforma_id left join users s on s.id = bc.signe_par "
                + "left join comptes_tresorerie c on c.id = bc.compte_id"
                + ComptesService.joinImputation("bc.ligne_budget_id")
                + "where bc.id = :id and bc.is_deleted = false").setParameter("id", id).getResultList();
        if (r.isEmpty()) {
            throw new BusinessException("Bon de commande introuvable");
        }
        Object[] x = r.get(0);
        List<Object[]> arts = em.createNativeQuery("select ordre, designation, unite, quantite, prix_unitaire, prix_total "
                + "from bon_commande_articles where bon_commande_id = :id order by ordre").setParameter("id", id).getResultList();
        List<Article> articles = arts.stream().map(a -> new Article(entier(a[0]), str(a[1]), str(a[2]), dec(a[3]), dec(a[4]), dec(a[5])))
                .toList();
        BigDecimal total = dec(x[18]);
        String statut = str(x[17]);
        String signe = str(x[12]);
        return new BonFiche(uuid(x[0]), str(x[1]), uuid(x[2]), str(x[3]), str(x[4]), uuid(x[5]), str(x[6]), str(x[7]),
                uuid(x[8]), str(x[9]), str(x[10]), jour(x[11]), signe == null || signe.isEmpty() ? null : signe, jour(x[13]),
                str(x[14]), jour(x[15]), str(x[16]), statut, articles, total, Montants.enLettres(total),
                suivi(id, statut, jour(x[11]), jour(x[15]), jour(x[20])), str(x[19]), jour(x[20]), bool(x[21]), bool(x[22]),
                uuid(x[23]), str(x[24]), bool(x[26]), str(x[27]), str(x[28]), str(x[29]));
    }

    /** Émis → Livré → Facturé → Payé. */
    private List<Etape> suivi(UUID id, String statut, LocalDate emis, LocalDate livre, LocalDate facture) {
        int rang = List.of("EN_VALIDATION", "EMIS", "LIVRE", "FACTURE", "PAYE").indexOf(statut);
        Object paye = em.createNativeQuery("select max(d.date_paiement) from decaissements_af d join lignes_appel_fonds l "
                + "on l.id = d.ligne_appel_fonds_id where l.origine = 'FACTURE' and l.origine_id = :id")
                .setParameter("id", id).getSingleResult();
        List<Etape> etapes = new ArrayList<>();
        etapes.add(etape("Émis", rang, 1, emis));
        etapes.add(etape("Livré", rang, 2, livre));
        etapes.add(etape("Facturé", rang, 3, facture));
        etapes.add(etape("Payé", rang, 4, jour(paye)));
        return etapes;
    }

    private static Etape etape(String libelle, int rang, int position, LocalDate date) {
        String etat = rang >= position ? "FAIT" : rang == position - 1 ? "EN_COURS" : "A_VENIR";
        return new Etape(libelle, etat, null, "FAIT".equals(etat) && date != null ? date.atStartOfDay() : null);
    }

    /** Réception de la commande, avec le bon de livraison. */
    public void livrer(UUID id, LocalDate date, MultipartFile bonLivraison) {
        exigerStatut(id, "EMIS", "Seul un bon émis peut être réceptionné");
        Pieces.Depot depot = pieces.deposer("bons/" + id, bonLivraison);
        em.createNativeQuery("update bons_commande set statut = 'LIVRE', date_livraison = :d, "
                + "bon_livraison_chemin = coalesce(:c, bon_livraison_chemin), updated_at = now() where id = :id")
                .setParameter("d", date == null ? LocalDate.now() : date).setParameter("c", depot == null ? null : depot.chemin())
                .setParameter("id", id).executeUpdate();
    }

    /** Facture reçue : le bon devient une demande validée à intégrer dans un appel de fonds. */
    public void facturer(UUID id, String numero, LocalDate date, MultipartFile facture) {
        exigerStatut(id, "LIVRE", "Le bon doit être livré avant la facture");
        if (numero == null || numero.isBlank()) {
            throw new BusinessException("Le n° de facture est obligatoire");
        }
        Pieces.Depot depot = pieces.deposer("bons/" + id, facture);
        em.createNativeQuery("update bons_commande set statut = 'FACTURE', facture_numero = :n, facture_date = :d, "
                + "facture_chemin = coalesce(:c, facture_chemin), updated_at = now() where id = :id")
                .setParameter("n", numero.trim()).setParameter("d", date == null ? LocalDate.now() : date)
                .setParameter("c", depot == null ? null : depot.chemin()).setParameter("id", id).executeUpdate();
    }

    /** Bon signé (scan) joint au bon émis. */
    public void joindreBonSigne(UUID id, MultipartFile fichier) {
        Pieces.Depot depot = pieces.deposer("bons/" + id, fichier);
        if (depot == null) {
            throw new BusinessException("Joignez le bon signé");
        }
        em.createNativeQuery("update bons_commande set bon_signe_chemin = :c, updated_at = now() where id = :id and is_deleted = false")
                .setParameter("c", depot.chemin()).setParameter("id", id).executeUpdate();
    }

    /** Document d'un bon : LIVRAISON, FACTURE ou SIGNE. */
    @Transactional(readOnly = true)
    public DecaissementService.Fichier document(UUID id, String type) {
        String colonne = switch (type == null ? "" : type) {
            case "LIVRAISON" -> "bon_livraison_chemin";
            case "FACTURE" -> "facture_chemin";
            case "SIGNE" -> "bon_signe_chemin";
            default -> throw new BusinessException("Document inconnu");
        };
        List<?> r = em.createNativeQuery("select " + colonne + " from bons_commande where id = :id").setParameter("id", id).getResultList();
        if (r.isEmpty() || r.get(0) == null) {
            throw new BusinessException("Aucun document");
        }
        String chemin = str(r.get(0));
        return new DecaissementService.Fichier(chemin.substring(chemin.lastIndexOf('/') + 1), Pieces.type(chemin), pieces.lire(chemin));
    }

    /** Pièce d'une offre de pro forma. */
    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public DecaissementService.Fichier pieceOffre(UUID offreId) {
        List<Object[]> r = em.createNativeQuery("select piece_chemin, piece_nom from proforma_offres where id = :id")
                .setParameter("id", offreId).getResultList();
        if (r.isEmpty() || r.get(0)[0] == null) {
            throw new BusinessException("Aucune pièce jointe");
        }
        String chemin = str(r.get(0)[0]);
        return new DecaissementService.Fichier(str(r.get(0)[1]), Pieces.type(chemin), pieces.lire(chemin));
    }

    private void exigerStatut(UUID id, String statut, String message) {
        List<?> r = em.createNativeQuery("select statut from bons_commande where id = :id and is_deleted = false")
                .setParameter("id", id).getResultList();
        if (r.isEmpty()) {
            throw new BusinessException("Bon de commande introuvable");
        }
        if (!statut.equals(str(r.get(0)))) {
            throw new BusinessException(message);
        }
    }

    // ── Circuit du bon de commande ──────────────────────────────────────────

    @Transactional(readOnly = true)
    public boolean estBon(UUID id) {
        return !em.createNativeQuery("select 1 from bons_commande where id = :id").setParameter("id", id).getResultList().isEmpty();
    }

    /** Validation RAF puis Directeur exécutif ; la dernière signature émet le bon. */
    public void validerBon(UUID id, User user) {
        exigerStatut(id, "EN_VALIDATION", "Ce bon de commande n'attend pas de validation");
        Avancement av = circuit.valider(TypeCircuit.ACHAT, id, user, null);
        if (av.terminee()) {
            em.createNativeQuery("update bons_commande set statut = 'EMIS', date_emission = current_date, signe_par = :u, "
                    + "updated_at = now() where id = :id").setParameter("u", user.getId()).setParameter("id", id).executeUpdate();
        }
    }

    /** Renvoi : le bon est annulé et la pro forma revient « À comparer » pour un nouveau choix. */
    public void renvoyerBon(UUID id, String motif, User user) {
        exigerStatut(id, "EN_VALIDATION", "Ce bon de commande n'attend pas de validation");
        circuit.renvoyer(TypeCircuit.ACHAT, id, user, motif);
        em.createNativeQuery("update demandes_proforma set statut = 'A_COMPARER', updated_at = now() "
                + "where id = (select proforma_id from bons_commande where id = :id)").setParameter("id", id).executeUpdate();
        em.createNativeQuery("update bons_commande set is_deleted = true, updated_at = now() where id = :id")
                .setParameter("id", id).executeUpdate();
    }

    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public Optional<LigneAValider> ligneBon(UUID id) {
        List<Object[]> r = em.createNativeQuery("select bc.numero, 'Bon de commande · ' || fo.nom, " + nomUser("u") + ", "
                + "coalesce(p.nom_court, p.titre), bc.total_ttc, bc.created_at from bons_commande bc "
                + "join fournisseurs fo on fo.id = bc.fournisseur_id left join users u on u.id = bc.created_by "
                + "left join projets p on p.id = bc.projet_id where bc.id = :id").setParameter("id", id).getResultList();
        return r.stream().findFirst().map(x -> new LigneAValider(str(x[0]), str(x[1]), str(x[2]), str(x[3]), dec(x[4]), null, instant(x[5])));
    }

    private static String vide(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    /** Compte de trésorerie par défaut, pour le formulaire du bon. */
    @Transactional(readOnly = true)
    public UUID comptePourLigne(UUID ligneBudgetId) {
        UUID c = compteDeLigne(ligneBudgetId);
        return c == null ? null : comptes.compte(c).id();
    }
}
