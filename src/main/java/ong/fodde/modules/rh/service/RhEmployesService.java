package ong.fodde.modules.rh.service;

import static ong.fodde.modules.rh.service.RhSql.dec;
import static ong.fodde.modules.rh.service.RhSql.jour;
import static ong.fodde.modules.rh.service.RhSql.texte;
import static ong.fodde.modules.rh.service.RhSql.uuid;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import ong.fodde.modules.rh.dto.RhRafDtos.EmployesTableau;
import ong.fodde.modules.rh.dto.RhRafDtos.KpiEmployes;
import ong.fodde.modules.rh.dto.RhRafDtos.LigneEmploye;

/**
 * Page Employés de la RAF : chiffres clés et liste. Contrat affiché : le contrat actif, sinon le plus
 * récent. Dossier incomplet : fiche active sans contrat actif, ou contrat actif à salaire 0.
 */
@Service
@Transactional(readOnly = true)
public class RhEmployesService {

    static final int JOURS_FIN_CONTRAT = 30;

    /** Ordre d'affichage des services, puis par nom ; les sortis en dernier. */
    private static final List<String> ORDRE_SERVICES = List.of(
            "secrétariat exécutif", "direction", "administration et finances", "comptabilité",
            "ressources humaines", "suivi-évaluation", "programmes", "communication",
            "éducation au développement", "logistique");

    @PersistenceContext
    private EntityManager em;

    private final EffectifRH effectif;

    public RhEmployesService(EffectifRH effectif) {
        this.effectif = effectif;
    }

    /** Fiche et dernier contrat (actif en priorité), pour la page Employés et le formulaire d'affectation. */
    static final String FICHES_ET_CONTRATS =
            "select e.id, e.nom, e.prenom, e.poste, coalesce(e.departement, e.service), cast(e.statut as text), "
            + "cast(c.type_contrat as text), c.date_fin, cast(c.statut as text), c.salaire_base "
            + "from employes e left join lateral (select * from contrats c where c.employe_id = e.id "
            + "and c.is_deleted = false order by (cast(c.statut as text) = 'ACTIF') desc, c.date_debut desc limit 1) c on true "
            + "where e.is_deleted = false";

    @SuppressWarnings("unchecked")
    public EmployesTableau tableau(LocalDate aujourdhui) {
        List<Object[]> fiches = em.createNativeQuery(FICHES_ET_CONTRATS).getResultList();
        Map<UUID, LocalDate> enConge = effectif.enConge(aujourdhui);
        Map<UUID, Set<String>> projets = projetsEnCours(aujourdhui);

        List<LigneEmploye> lignes = new ArrayList<>();
        int actifs = 0;
        int finsContrat = 0;
        int incomplets = 0;
        for (Object[] f : fiches) {
            UUID id = uuid(f[0]);
            String statutFiche = texte(f[5]);
            String statutContrat = texte(f[8]);
            LocalDate finContrat = jour(f[7]);
            boolean actif = "ACTIF".equals(statutFiche);
            boolean contratActif = "ACTIF".equals(statutContrat);
            if (actif) {
                actifs++;
                BigDecimal salaire = dec(f[9]);
                if (!contratActif || salaire == null || salaire.signum() == 0) {
                    incomplets++;
                }
                if (contratActif && finContrat != null && !finContrat.isBefore(aujourdhui)
                        && !finContrat.isAfter(aujourdhui.plusDays(JOURS_FIN_CONTRAT))) {
                    finsContrat++;
                }
            }
            String statut = switch (statutFiche == null ? "" : statutFiche) {
                case "PARTI" -> "SORTI";
                case "SUSPENDU" -> "SUSPENDU";
                default -> enConge.containsKey(id) ? "EN_CONGE" : "EN_POSTE";
            };
            lignes.add(new LigneEmploye(id, texte(f[1]), texte(f[2]), texte(f[3]), texte(f[4]),
                    List.copyOf(projets.getOrDefault(id, Set.of())), texte(f[6]), finContrat, statut));
        }
        lignes.sort(Comparator.comparing((LigneEmploye l) -> "SORTI".equals(l.statut()))
                .thenComparingInt(l -> rangService(l.service()))
                .thenComparing(l -> l.nom() == null ? "" : l.nom(), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(l -> l.prenom() == null ? "" : l.prenom(), String.CASE_INSENSITIVE_ORDER));

        LocalDate retourAvant = enConge.values().stream().filter(d -> d != null).max(Comparator.naturalOrder())
                .map(d -> d.plusDays(1)).orElse(null);
        KpiEmployes kpi = new KpiEmployes(actifs - enConge.size(), fiches.size(), enConge.size(), retourAvant,
                finsContrat, incomplets);
        return new EmployesTableau(aujourdhui, kpi, lignes);
    }

    public static int rangService(String service) {
        if (service == null) {
            return ORDRE_SERVICES.size();
        }
        int i = ORDRE_SERVICES.indexOf(service.toLowerCase(java.util.Locale.FRENCH));
        return i < 0 ? ORDRE_SERVICES.size() : i;
    }

    /** Projets sur lesquels chaque employé est affecté ce jour (nom court, sinon titre). */
    @SuppressWarnings("unchecked")
    Map<UUID, Set<String>> projetsEnCours(LocalDate jour) {
        List<Object[]> lignes = em.createNativeQuery(
                "select q.employe_id, coalesce(p.nom_court, p.titre) from equipe_projet_employes q "
                + "join projets p on p.id = q.projet_id where q.is_deleted = false and p.is_deleted = false "
                + "and q.date_debut <= :jour and (q.date_fin is null or q.date_fin >= :jour) "
                + "order by 2")
                .setParameter("jour", jour).getResultList();
        Map<UUID, Set<String>> map = new HashMap<>();
        for (Object[] l : lignes) {
            map.computeIfAbsent(uuid(l[0]), k -> new LinkedHashSet<>()).add(texte(l[1]));
        }
        return map;
    }
}
