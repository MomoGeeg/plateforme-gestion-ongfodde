package ong.fodde.modules.rh.service;

import static ong.fodde.modules.rh.service.RhSql.dec;
import static ong.fodde.modules.rh.service.RhSql.entier;
import static ong.fodde.modules.rh.service.RhSql.jour;
import static ong.fodde.modules.rh.service.RhSql.texte;
import static ong.fodde.modules.rh.service.RhSql.uuid;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import ong.fodde.modules.rh.dto.RhRafDtos.AvancementService;
import ong.fodde.modules.rh.dto.RhRafDtos.Campagne;
import ong.fodde.modules.rh.dto.RhRafDtos.Evaluateur;
import ong.fodde.modules.rh.dto.RhRafDtos.EvaluationsTableau;
import ong.fodde.modules.rh.dto.RhRafDtos.KpiEvaluations;
import ong.fodde.modules.rh.dto.RhRafDtos.LigneEvaluation;
import ong.fodde.modules.rh.dto.RhRafDtos.NouvelleCampagne;
import ong.fodde.modules.rh.dto.RhRafDtos.Planification;
import ong.fodde.modules.rh.dto.RhRafDtos.Realisation;
import ong.fodde.shared.exception.BusinessException;
import ong.fodde.shared.exception.ResourceNotFoundException;

/**
 * Page Évaluations de la RAF : une campagne par année, une évaluation par employé actif.
 * Étapes enregistrées : A_PLANIFIER, PLANIFIEE, REALISEE. « En retard » est calculé : date prévue
 * dépassée et évaluation non réalisée.
 */
@Service
@Transactional
public class RhEvaluationsService {

    /** Rôles proposés comme évaluateurs. */
    static final Set<String> ROLES_EVALUATEURS = Set.of(
            "ROLE_SE", "ROLE_RAF", "ROLE_RESPONSABLE_PROGRAMMES", "ROLE_SUPERVISEUR", "ROLE_CHARGE_PROGRAMME");

    @PersistenceContext
    private EntityManager em;

    /** Statut affiché d'une évaluation. */
    static String statut(String etape, LocalDate datePrevue, LocalDate aujourdhui) {
        if ("REALISEE".equals(etape)) {
            return "REALISEE";
        }
        if (datePrevue != null && datePrevue.isBefore(aujourdhui)) {
            return "EN_RETARD";
        }
        return "PLANIFIEE".equals(etape) ? "PLANIFIEE" : "A_PLANIFIER";
    }

    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public EvaluationsTableau tableau(LocalDate aujourdhui, Integer annee) {
        List<Object[]> campagnes = em.createNativeQuery(
                "select id, annee, date_cloture from campagnes_evaluation order by annee desc").getResultList();
        List<Integer> annees = campagnes.stream().map(c -> entier(c[1])).toList();
        List<Evaluateur> evaluateurs = evaluateurs();
        Object[] choisie = campagnes.stream()
                .filter(c -> annee != null ? entier(c[1]) == annee : entier(c[1]) == aujourdhui.getYear())
                .findFirst()
                .orElse(annee == null && !campagnes.isEmpty() ? campagnes.get(0) : null);
        if (choisie == null) {
            if (annee != null) {
                throw new ResourceNotFoundException("Aucune campagne d'évaluations pour " + annee);
            }
            return new EvaluationsTableau(aujourdhui, annees, null, new KpiEvaluations(0, 0, 0, null, 0),
                    List.of(), List.of(), evaluateurs);
        }
        Campagne campagne = new Campagne(uuid(choisie[0]), entier(choisie[1]), jour(choisie[2]));

        List<Object[]> lignes = em.createNativeQuery(
                "select ev.id, e.id, e.nom, e.prenom, e.poste, coalesce(e.departement, e.service), ev.evaluateur_id, "
                + "trim(coalesce(u.prenom, '') || ' ' || coalesce(u.nom, '')), ev.date_prevue, ev.etape, ev.note_globale "
                + "from evaluations ev join employes e on e.id = ev.employe_id left join users u on u.id = ev.evaluateur_id "
                + "where ev.campagne_id = :c and ev.is_deleted = false order by e.nom, e.prenom")
                .setParameter("c", campagne.id()).getResultList();

        List<LigneEvaluation> evaluations = new ArrayList<>();
        Map<String, int[]> parService = new LinkedHashMap<>();
        int realisees = 0;
        int retard = 0;
        int notees = 0;
        BigDecimal somme = BigDecimal.ZERO;
        for (Object[] l : lignes) {
            LocalDate prevue = jour(l[8]);
            String statut = statut(texte(l[9]), prevue, aujourdhui);
            BigDecimal note = dec(l[10]);
            String evaluateur = texte(l[7]);
            evaluations.add(new LigneEvaluation(uuid(l[0]), uuid(l[1]), texte(l[2]), texte(l[3]), texte(l[4]),
                    uuid(l[6]), evaluateur == null || evaluateur.isBlank() ? null : evaluateur, prevue, statut, note));
            String service = texte(l[5]) == null ? "Sans service" : texte(l[5]);
            int[] compte = parService.computeIfAbsent(service, k -> new int[2]);
            compte[1]++;
            if ("REALISEE".equals(statut)) {
                realisees++;
                compte[0]++;
            }
            if ("EN_RETARD".equals(statut)) {
                retard++;
            }
            if ("REALISEE".equals(statut) && note != null) {
                notees++;
                somme = somme.add(note);
            }
        }
        BigDecimal moyenne = notees == 0 ? null : somme.divide(BigDecimal.valueOf(notees), 1, RoundingMode.HALF_UP);
        List<AvancementService> services = parService.entrySet().stream()
                .map(e -> new AvancementService(e.getKey(), e.getValue()[0], e.getValue()[1]))
                .sorted(Comparator.comparingInt((AvancementService s) -> RhEmployesService.rangService(s.service()))
                        .thenComparing(AvancementService::service))
                .toList();
        return new EvaluationsTableau(aujourdhui, annees, campagne,
                new KpiEvaluations(lignes.size(), realisees, retard, moyenne, notees), services, evaluations, evaluateurs);
    }

    @SuppressWarnings("unchecked")
    private List<Evaluateur> evaluateurs() {
        List<Object[]> lignes = em.createNativeQuery(
                "select distinct u.id, trim(coalesce(u.prenom, '') || ' ' || coalesce(u.nom, '')) from users u "
                + "join user_roles ur on ur.user_id = u.id join roles r on r.id = ur.role_id "
                + "where u.is_deleted = false and cast(u.statut as text) = 'ACTIF' and r.nom in (:roles) order by 2")
                .setParameter("roles", ROLES_EVALUATEURS).getResultList();
        return lignes.stream().map(l -> new Evaluateur(uuid(l[0]), texte(l[1]))).toList();
    }

    /** Nouvelle campagne : une évaluation à planifier par employé actif. */
    public UUID nouvelleCampagne(NouvelleCampagne r, UUID auteur) {
        Number existe = (Number) em.createNativeQuery("select count(*) from campagnes_evaluation where annee = :a")
                .setParameter("a", r.annee()).getSingleResult();
        if (existe.intValue() > 0) {
            throw new BusinessException("Une campagne existe déjà pour " + r.annee());
        }
        if (r.dateCloture().getYear() < r.annee()) {
            throw new BusinessException("La date de clôture est avant l'année de la campagne");
        }
        UUID id = UUID.randomUUID();
        em.createNativeQuery("insert into campagnes_evaluation (id, annee, date_cloture, created_by) values (:id, :a, :d, :u)")
                .setParameter("id", id).setParameter("a", r.annee()).setParameter("d", r.dateCloture())
                .setParameter("u", auteur).executeUpdate();
        em.createNativeQuery(
                "insert into evaluations (employe_id, periode, statut, campagne_id, etape) "
                + "select e.id, :p, cast('EN_COURS' as statut_eval), :c, 'A_PLANIFIER' from employes e "
                + "where e.is_deleted = false and cast(e.statut as text) = 'ACTIF'")
                .setParameter("p", String.valueOf(r.annee())).setParameter("c", id).executeUpdate();
        return id;
    }

    /** Planifie (ou replanifie) une évaluation non réalisée. Personne ne s'évalue soi-même. */
    public void planifier(UUID id, Planification r) {
        Object[] ev = evaluation(id);
        if ("REALISEE".equals(texte(ev[1]))) {
            throw new BusinessException("Cette évaluation est déjà réalisée");
        }
        boolean evaluateurValide = evaluateurs().stream().anyMatch(e -> e.id().equals(r.evaluateurId()));
        if (!evaluateurValide) {
            throw new BusinessException("Évaluateur inconnu");
        }
        if (r.evaluateurId().equals(uuid(ev[2]))) {
            throw new BusinessException("Un employé ne s'évalue pas lui-même");
        }
        em.createNativeQuery("update evaluations set date_prevue = :d, evaluateur_id = :u, etape = 'PLANIFIEE', "
                + "updated_at = now() where id = :id")
                .setParameter("d", r.datePrevue()).setParameter("u", r.evaluateurId()).setParameter("id", id)
                .executeUpdate();
    }

    /** Enregistre la note d'une évaluation planifiée. */
    public void realiser(UUID id, Realisation r, LocalDate aujourdhui) {
        Object[] ev = evaluation(id);
        if (ev[3] == null) {
            throw new BusinessException("Planifiez d'abord l'évaluation (évaluateur et date)");
        }
        boolean avecCommentaire = r.commentaires() != null && !r.commentaires().isBlank();
        var requete = em.createNativeQuery("update evaluations set note_globale = :n, date_evaluation = :d, "
                + (avecCommentaire ? "commentaires = :c, " : "")
                + "etape = 'REALISEE', statut = cast('VALIDEE' as statut_eval), updated_at = now() where id = :id")
                .setParameter("n", r.note())
                .setParameter("d", r.dateEvaluation() == null ? aujourdhui : r.dateEvaluation())
                .setParameter("id", id);
        if (avecCommentaire) {
            requete.setParameter("c", r.commentaires().trim());
        }
        requete.executeUpdate();
    }

    /** [id, etape, compte de l'employé évalué, evaluateur]. */
    @SuppressWarnings("unchecked")
    private Object[] evaluation(UUID id) {
        List<Object[]> l = em.createNativeQuery(
                "select ev.id, ev.etape, e.user_id, ev.evaluateur_id from evaluations ev join employes e on e.id = ev.employe_id "
                + "where ev.id = :id and ev.is_deleted = false")
                .setParameter("id", id).getResultList();
        if (l.isEmpty()) {
            throw new ResourceNotFoundException("Évaluation introuvable : " + id);
        }
        return l.get(0);
    }
}
