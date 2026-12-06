package ong.fodde.modules.financier.service;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import jakarta.persistence.EntityManager;
import ong.fodde.modules.financier.dto.SuiviBudgetaireDtos.BudgetProjetLigne;
import ong.fodde.modules.financier.dto.SuiviBudgetaireDtos.ConventionResume;
import ong.fodde.modules.financier.dto.SuiviBudgetaireDtos.FicheBudget;
import ong.fodde.modules.financier.dto.SuiviBudgetaireDtos.LigneSuivi;
import ong.fodde.modules.financier.dto.SuiviBudgetaireDtos.ReamenagementRequest;
import ong.fodde.modules.financier.dto.SuiviBudgetaireDtos.ReamenagementResume;
import ong.fodde.modules.ged.service.StockageFichierService;
import ong.fodde.shared.exception.BusinessException;
import ong.fodde.shared.exception.ResourceNotFoundException;

/**
 * Suivi budgétaire des projets et réaménagements budgétaires.
 *
 * <p>Budget révisé d'une ligne = montant_prevu (initial) + montant_reamenage (réaménagements validés
 * par le Directeur exécutif). Engagé affiché = dépenses en cours (montant_engage) + dépenses payées
 * (montant_depense). Reste = révisé - engagé.
 *
 * <p>Réaménagement : le RP propose (SOUMIS), le RAF valide (VALIDE_RAF), le Directeur exécutif
 * valide (VALIDE_DE, appliqué aux lignes) ; chacun peut renvoyer avec un motif (RENVOYE).
 * Au-delà de 10 % du budget révisé de la ligne qui reçoit, l'accord écrit du bailleur est exigé
 * avant la validation du Directeur exécutif.
 */
@Service
@Transactional
public class SuiviBudgetaireService {

    public static final BigDecimal SEUIL_ACCORD_BAILLEUR = new BigDecimal("0.10");
    private static final List<String> STATUTS_VISIBLES =
            List.of("ACTIF", "EN_VALIDATION", "SUSPENDU", "EN_CLOTURE", "CLOTURE");
    private static final String LIGNES_DU_PROJET =
            "from lignes_budgetaires l join allocations_projets a on a.id = l.allocation_projet_id "
            + "join budgets_annuels ba on ba.id = a.budget_annuel_id "
            + "where a.projet_id = p.id and l.is_deleted = false and a.is_deleted = false "
            + "and (:ex = 0 or ba.exercice = :ex)";

    private final EntityManager em;
    private final StockageFichierService stockage;

    public SuiviBudgetaireService(EntityManager em, StockageFichierService stockage) {
        this.em = em;
        this.stockage = stockage;
    }

    // ── Liste « Budgets des projets » ───────────────────────────────────────

    @SuppressWarnings("unchecked")
    @Transactional(readOnly = true)
    public List<BudgetProjetLigne> lister(Integer exercice) {
        int ex = exercice == null ? 0 : exercice;
        List<Object[]> lignes = em.createNativeQuery(
                "select p.id, p.code, p.titre, cast(p.statut as text), p.date_fin, p.budget_total, "
                + "(select string_agg(distinct b.nom, '|') from financements f join bailleurs b on b.id = f.bailleur_id "
                + "   where f.projet_id = p.id and f.is_deleted = false), "
                + "(select count(*) " + LIGNES_DU_PROJET + "), "
                + "(select sum(l.montant_prevu + l.montant_reamenage) " + LIGNES_DU_PROJET + "), "
                + "(select count(*) from versements_bailleur v join financements f on f.id = v.financement_id "
                + "   where f.projet_id = p.id and v.is_deleted = false and f.is_deleted = false), "
                + "(select coalesce(sum(v.montant), 0) from versements_bailleur v join financements f on f.id = v.financement_id "
                + "   where f.projet_id = p.id and v.is_deleted = false and f.is_deleted = false "
                + "   and (:ex = 0 or extract(year from v.date_reception) = :ex)), "
                + "(select coalesce(sum(d.montant), 0) from depenses d where d.projet_id = p.id and d.is_deleted = false "
                + "   and cast(d.statut as text) = 'VALIDEE' and (:ex = 0 or extract(year from d.date_depense) = :ex)), "
                + "(select count(*) from avances av where av.projet_id = p.id and av.is_deleted = false), "
                + "(select coalesce(sum(av.montant - coalesce(av.montant_justifie, 0)), 0) from avances av "
                + "   where av.projet_id = p.id and av.is_deleted = false and cast(av.statut as text) <> 'SOLDEE'), "
                + "(select min(av.date_octroi) from avances av where av.projet_id = p.id and av.is_deleted = false "
                + "   and cast(av.statut as text) <> 'SOLDEE' and av.montant > coalesce(av.montant_justifie, 0)), "
                + "(select m.avancement_reel from projet_avancement_mensuel m where m.projet_id = p.id "
                + "   order by m.mois desc limit 1), "
                + "pg.id, pg.code, pg.titre "
                + "from projets p left join programmes pg on pg.id = p.programme_id "
                + "where p.is_deleted = false and cast(p.statut as text) in (:statuts) "
                + "order by pg.code, p.code")
                .setParameter("ex", ex)
                .setParameter("statuts", STATUTS_VISIBLES)
                .getResultList();

        List<BudgetProjetLigne> resultat = new ArrayList<>();
        for (Object[] r : lignes) {
            long nbLignes = num(r[7]);
            BigDecimal budget = nbLignes > 0 ? dec(r[8]) : (ex == 0 ? dec(r[5]) : null);
            BigDecimal recu = num(r[9]) > 0 ? dec(r[10]) : null;
            BigDecimal debloque = num(r[12]) > 0 ? dec(r[13]) : null;
            List<String> bailleurs = r[6] == null ? List.of() : Arrays.asList(((String) r[6]).split("\\|"));
            resultat.add(new BudgetProjetLigne(uuid(r[0]), (String) r[1], (String) r[2], (String) r[3],
                    uuid(r[16]), (String) r[17], (String) r[18], bailleurs, jour(r[4]), budget, recu, dec(r[11]), debloque, jour(r[14]), dec(r[15])));
        }
        return resultat;
    }

    // ── Fiche budget d'un projet ────────────────────────────────────────────

    @SuppressWarnings("unchecked")
    @Transactional(readOnly = true)
    public FicheBudget fiche(UUID projetId) {
        Object[] p = (Object[]) premier(em.createNativeQuery(
                "select id, code, titre, date_debut, date_fin from projets where id = :id and is_deleted = false")
                .setParameter("id", projetId))
                .orElseThrow(() -> new ResourceNotFoundException("Projet non trouvé : " + projetId));

        ConventionResume convention = ((List<Object[]>) em.createNativeQuery(
                "select f.id, b.nom, f.reference_convention, f.date_debut, f.date_fin, f.taux_frais_gestion "
                + "from financements f left join bailleurs b on b.id = f.bailleur_id "
                + "where f.projet_id = :id and f.is_deleted = false order by f.date_debut nulls last, f.created_at limit 1")
                .setParameter("id", projetId).getResultList()).stream()
                .map(r -> new ConventionResume(uuid(r[0]), (String) r[1], (String) r[2], jour(r[3]), jour(r[4]), dec(r[5])))
                .findFirst().orElse(null);

        List<LigneSuivi> lignes = new ArrayList<>();
        for (Object[] r : (List<Object[]>) em.createNativeQuery(
                "select l.id, l.code, l.intitule, l.categorie, ba.exercice, l.montant_prevu, l.montant_reamenage, "
                + "coalesce(l.montant_engage, 0) + coalesce(l.montant_depense, 0), "
                + "(select coalesce(sum(-rl.variation), 0) from reamenagement_lignes rl "
                + "   join reamenagements re on re.id = rl.reamenagement_id "
                + "   where rl.ligne_budgetaire_id = l.id and rl.variation < 0 and re.is_deleted = false "
                + "   and re.statut in ('SOUMIS', 'VALIDE_RAF')) "
                + "from lignes_budgetaires l join allocations_projets a on a.id = l.allocation_projet_id "
                + "join budgets_annuels ba on ba.id = a.budget_annuel_id "
                + "where a.projet_id = :id and l.is_deleted = false and a.is_deleted = false "
                + "order by ba.exercice, case when lower(l.intitule) like 'frais de gestion%' then 1 else 0 end, "
                + "l.created_at, l.code")
                .setParameter("id", projetId).getResultList()) {
            BigDecimal initial = dec(r[5]);
            BigDecimal ream = dec(r[6]);
            BigDecimal revise = initial.add(ream);
            BigDecimal engage = dec(r[7]);
            lignes.add(new LigneSuivi(uuid(r[0]), (String) r[1], (String) r[2], (String) r[3], (Integer) r[4],
                    initial, ream, revise, engage, revise.subtract(engage), dec(r[8])));
        }

        return new FicheBudget(uuid(p[0]), (String) p[1], (String) p[2], jour(p[3]), jour(p[4]), convention,
                lignes, reamenagements(projetId));
    }

    @SuppressWarnings("unchecked")
    @Transactional(readOnly = true)
    public List<ReamenagementResume> reamenagements(UUID projetId) {
        List<ReamenagementResume> res = new ArrayList<>();
        for (Object[] r : (List<Object[]>) em.createNativeQuery(
                "select r.id, "
                + "(select rl.ligne_budgetaire_id from reamenagement_lignes rl where rl.reamenagement_id = r.id and rl.variation < 0 limit 1), "
                + "(select rl.ligne_budgetaire_id from reamenagement_lignes rl where rl.reamenagement_id = r.id and rl.variation > 0 limit 1), "
                + "(select rl.variation from reamenagement_lignes rl where rl.reamenagement_id = r.id and rl.variation > 0 limit 1), "
                + "r.motif, r.statut, r.motif_rejet, r.propose_par, r.created_at, r.valide_raf_par, r.date_valide_raf, "
                + "r.valide_de_par, r.date_valide_de, r.renvoye_par, r.date_renvoi, r.accord_bailleur_nom "
                + "from reamenagements r where r.projet_id = :id and r.is_deleted = false order by r.created_at desc")
                .setParameter("id", projetId).getResultList()) {
            res.add(new ReamenagementResume(uuid(r[0]), uuid(r[1]), uuid(r[2]), dec(r[3]), (String) r[4],
                    (String) r[5], (String) r[6], uuid(r[7]), moment(r[8]), uuid(r[9]), moment(r[10]),
                    uuid(r[11]), moment(r[12]), uuid(r[13]), moment(r[14]), (String) r[15]));
        }
        return res;
    }

    // ── Réaménagement : proposition et circuit ──────────────────────────────

    public ReamenagementResume proposer(UUID projetId, ReamenagementRequest req, UUID auteur) {
        if (req == null || req.ligneOrigineId() == null || req.ligneDestinationId() == null) {
            throw new BusinessException("Choisissez la ligne d'origine et la ligne qui reçoit");
        }
        if (req.ligneOrigineId().equals(req.ligneDestinationId())) {
            throw new BusinessException("Les deux lignes doivent être différentes");
        }
        if (req.montant() == null || req.montant().signum() <= 0) {
            throw new BusinessException("Le montant doit être supérieur à zéro");
        }
        if (req.justification() == null || req.justification().isBlank()) {
            throw new BusinessException("La justification est obligatoire");
        }
        LigneSuivi origine = ligneDuProjet(projetId, req.ligneOrigineId());
        ligneDuProjet(projetId, req.ligneDestinationId());
        BigDecimal disponible = origine.reste().subtract(origine.enCoursDeReamenagement());
        if (req.montant().compareTo(disponible) > 0) {
            throw new BusinessException("Le montant dépasse le reste de la ligne « " + origine.intitule()
                    + " » (" + disponible.setScale(0, RoundingMode.DOWN).toPlainString() + " F disponibles)");
        }

        UUID id = UUID.randomUUID();
        em.createNativeQuery("insert into reamenagements (id, projet_id, motif, statut, propose_par, created_at, is_deleted) "
                + "values (:id, :projet, :motif, 'SOUMIS', :auteur, now(), false)")
                .setParameter("id", id).setParameter("projet", projetId)
                .setParameter("motif", req.justification().trim()).setParameter("auteur", auteur)
                .executeUpdate();
        ajouterVariation(id, req.ligneOrigineId(), req.montant().negate());
        ajouterVariation(id, req.ligneDestinationId(), req.montant());
        return trouver(id);
    }

    public ReamenagementResume validerRaf(UUID id, UUID auteur) {
        ReamenagementResume r = trouver(id);
        exigerStatut(r, "SOUMIS");
        em.createNativeQuery("update reamenagements set statut = 'VALIDE_RAF', valide_raf_par = :u, "
                + "date_valide_raf = now(), updated_at = now() where id = :id")
                .setParameter("u", auteur).setParameter("id", id).executeUpdate();
        return trouver(id);
    }

    /** Validation du Directeur exécutif : contrôle l'accord du bailleur, puis applique le transfert aux lignes. */
    public ReamenagementResume validerDe(UUID id, UUID auteur) {
        ReamenagementResume r = trouver(id);
        exigerStatut(r, "VALIDE_RAF");
        UUID projetId = projetDe(id);
        LigneSuivi origine = ligneDuProjet(projetId, r.ligneOrigineId());
        LigneSuivi destination = ligneDuProjet(projetId, r.ligneDestinationId());
        if (accordBailleurRequis(r.montant(), destination.revise()) && r.accordBailleurNom() == null) {
            throw new BusinessException("Plus de 10 % de la ligne : accord écrit du bailleur requis.");
        }
        if (r.montant().compareTo(origine.reste()) > 0) {
            throw new BusinessException("Le montant dépasse désormais le reste de la ligne « " + origine.intitule() + " »");
        }
        appliquer(r.ligneOrigineId(), r.montant().negate());
        appliquer(r.ligneDestinationId(), r.montant());
        em.createNativeQuery("update reamenagements set statut = 'VALIDE_DE', valide_de_par = :u, "
                + "date_valide_de = now(), updated_at = now() where id = :id")
                .setParameter("u", auteur).setParameter("id", id).executeUpdate();
        return trouver(id);
    }

    public ReamenagementResume renvoyer(UUID id, String motif, UUID auteur) {
        ReamenagementResume r = trouver(id);
        if (!"SOUMIS".equals(r.statut()) && !"VALIDE_RAF".equals(r.statut())) {
            throw new BusinessException("Ce réaménagement n'est plus en cours de validation");
        }
        if (motif == null || motif.isBlank()) {
            throw new BusinessException("Le motif du renvoi est obligatoire");
        }
        em.createNativeQuery("update reamenagements set statut = 'RENVOYE', motif_rejet = :m, renvoye_par = :u, "
                + "date_renvoi = now(), updated_at = now() where id = :id")
                .setParameter("m", motif.trim()).setParameter("u", auteur).setParameter("id", id).executeUpdate();
        return trouver(id);
    }

    public ReamenagementResume deposerAccordBailleur(UUID id, MultipartFile fichier) {
        ReamenagementResume r = trouver(id);
        if (!"SOUMIS".equals(r.statut()) && !"VALIDE_RAF".equals(r.statut())) {
            throw new BusinessException("Ce réaménagement n'est plus en cours de validation");
        }
        if (fichier == null || fichier.isEmpty()) {
            throw new BusinessException("Ajoutez le fichier de l'accord du bailleur");
        }
        String nom = fichier.getOriginalFilename() == null ? "accord" : fichier.getOriginalFilename();
        String chemin = "reamenagements/" + id + "/" + UUID.randomUUID() + "-" + nom.replaceAll("[^A-Za-z0-9._-]", "_");
        try {
            stockage.deposer(chemin, fichier.getBytes(), fichier.getContentType());
        } catch (IOException e) {
            throw new BusinessException("Le fichier n'a pas pu être enregistré");
        }
        em.createNativeQuery("update reamenagements set accord_bailleur_chemin = :c, accord_bailleur_nom = :n, "
                + "updated_at = now() where id = :id")
                .setParameter("c", chemin).setParameter("n", nom).setParameter("id", id).executeUpdate();
        return trouver(id);
    }

    public record FichierAccord(String nom, byte[] contenu) {
    }

    @Transactional(readOnly = true)
    public FichierAccord lireAccordBailleur(UUID id) {
        Object[] r = (Object[]) premier(em.createNativeQuery(
                "select accord_bailleur_chemin, accord_bailleur_nom from reamenagements where id = :id and is_deleted = false")
                .setParameter("id", id))
                .orElseThrow(() -> new ResourceNotFoundException("Réaménagement non trouvé : " + id));
        if (r[0] == null) {
            throw new ResourceNotFoundException("Aucun accord du bailleur déposé");
        }
        return new FichierAccord((String) r[1], stockage.lire((String) r[0]));
    }

    /** Vrai si le montant dépasse 10 % du budget révisé de la ligne qui reçoit. */
    public static boolean accordBailleurRequis(BigDecimal montant, BigDecimal reviseDestination) {
        if (reviseDestination == null || reviseDestination.signum() <= 0) {
            return true;
        }
        return montant.compareTo(reviseDestination.multiply(SEUIL_ACCORD_BAILLEUR)) > 0;
    }

    // ── Outils ──────────────────────────────────────────────────────────────

    private LigneSuivi ligneDuProjet(UUID projetId, UUID ligneId) {
        return fiche(projetId).lignes().stream().filter(l -> l.id().equals(ligneId)).findFirst()
                .orElseThrow(() -> new BusinessException("Ligne budgétaire inconnue pour ce projet"));
    }

    private void ajouterVariation(UUID reamenagementId, UUID ligneId, BigDecimal variation) {
        em.createNativeQuery("insert into reamenagement_lignes (id, reamenagement_id, ligne_budgetaire_id, variation) "
                + "values (:id, :r, :l, :v)")
                .setParameter("id", UUID.randomUUID()).setParameter("r", reamenagementId)
                .setParameter("l", ligneId).setParameter("v", variation).executeUpdate();
    }

    private void appliquer(UUID ligneId, BigDecimal variation) {
        em.createNativeQuery("update lignes_budgetaires set montant_reamenage = montant_reamenage + :v, "
                + "updated_at = now() where id = :id")
                .setParameter("v", variation).setParameter("id", ligneId).executeUpdate();
    }

    private UUID projetDe(UUID reamenagementId) {
        return uuid(em.createNativeQuery("select projet_id from reamenagements where id = :id")
                .setParameter("id", reamenagementId).getSingleResult());
    }

    private ReamenagementResume trouver(UUID id) {
        Object projet = premier(em.createNativeQuery("select projet_id from reamenagements where id = :id and is_deleted = false")
                .setParameter("id", id))
                .orElseThrow(() -> new ResourceNotFoundException("Réaménagement non trouvé : " + id));
        return reamenagements(uuid(projet)).stream().filter(r -> r.id().equals(id)).findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Réaménagement non trouvé : " + id));
    }

    @SuppressWarnings("unchecked")
    private static java.util.Optional<Object> premier(jakarta.persistence.Query q) {
        return ((List<Object>) q.getResultList()).stream().findFirst();
    }

    private static void exigerStatut(ReamenagementResume r, String attendu) {
        if (!attendu.equals(r.statut())) {
            throw new BusinessException("Ce réaménagement n'est pas à cette étape de validation");
        }
    }

    private static UUID uuid(Object o) {
        if (o == null) {
            return null;
        }
        return o instanceof UUID u ? u : UUID.fromString(o.toString());
    }

    private static BigDecimal dec(Object o) {
        if (o == null) {
            return null;
        }
        return o instanceof BigDecimal b ? b : new BigDecimal(o.toString());
    }

    private static long num(Object o) {
        return o == null ? 0 : ((Number) o).longValue();
    }

    private static LocalDate jour(Object o) {
        if (o == null) {
            return null;
        }
        if (o instanceof LocalDate d) {
            return d;
        }
        return LocalDate.parse(o.toString().substring(0, 10));
    }

    private static LocalDateTime moment(Object o) {
        if (o == null) {
            return null;
        }
        if (o instanceof LocalDateTime t) {
            return t;
        }
        if (o instanceof Timestamp ts) {
            return ts.toLocalDateTime();
        }
        return LocalDateTime.parse(o.toString().replace(' ', 'T'));
    }
}
