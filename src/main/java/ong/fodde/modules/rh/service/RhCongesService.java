package ong.fodde.modules.rh.service;

import static ong.fodde.modules.rh.service.RhSql.dec;
import static ong.fodde.modules.rh.service.RhSql.entier;
import static ong.fodde.modules.rh.service.RhSql.instant;
import static ong.fodde.modules.rh.service.RhSql.jour;
import static ong.fodde.modules.rh.service.RhSql.texte;
import static ong.fodde.modules.rh.service.RhSql.uuid;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.circuits.entity.TypeCircuit;
import ong.fodde.modules.circuits.service.CircuitValidationService;
import ong.fodde.modules.rh.dto.RhRafDtos.Absence;
import ong.fodde.modules.rh.dto.RhRafDtos.Calendrier;
import ong.fodde.modules.rh.dto.RhRafDtos.CongesTableau;
import ong.fodde.modules.rh.dto.RhRafDtos.DemandeAValider;
import ong.fodde.modules.rh.dto.RhRafDtos.JourCalendrier;
import ong.fodde.modules.rh.dto.RhRafDtos.KpiConges;
import ong.fodde.modules.rh.dto.RhRafDtos.LigneCalendrier;
import ong.fodde.modules.rh.dto.RhRafDtos.SoldeEmploye;

/**
 * Page Congés de la RAF. Solde de l'année : acquis (soldes_conges, 30 jours si non renseigné) ;
 * pris = congés annuels approuvés commencés dans l'année ; restant = acquis moins pris.
 * Une demande « à valider » est EN_ATTENTE (ou VALIDE_RH, ancienne étape).
 */
@Service
@Transactional(readOnly = true)
public class RhCongesService {

    static final BigDecimal ACQUIS_PAR_DEFAUT = BigDecimal.valueOf(30);
    static final BigDecimal SEUIL_RESTANT = BigDecimal.valueOf(15);

    @PersistenceContext
    private EntityManager em;

    private final EffectifRH effectif;
    private final CalendrierConges calendrier;
    private final CircuitValidationService circuits;

    public RhCongesService(EffectifRH effectif, CalendrierConges calendrier, CircuitValidationService circuits) {
        this.effectif = effectif;
        this.calendrier = calendrier;
        this.circuits = circuits;
    }

    private record Conge(UUID id, UUID employeId, String nom, String prenom, String poste, String type,
                         LocalDate debut, LocalDate fin, int nbJours, String statut, LocalDateTime creeLe) {
        boolean aValider() {
            return "EN_ATTENTE".equals(statut) || "VALIDE_RH".equals(statut);
        }

        boolean couvre(LocalDate du, LocalDate au) {
            return !debut.isAfter(au) && !fin.isBefore(du);
        }
    }

    public CongesTableau tableau(LocalDate aujourdhui, YearMonth mois, User user) {
        int annee = aujourdhui.getYear();
        YearMonth affiche = mois == null ? YearMonth.from(aujourdhui) : mois;
        LocalDate debutMois = affiche.atDay(1);
        LocalDate finMois = affiche.atEndOfMonth();
        LocalDate semaineDu = aujourdhui.with(TemporalAdjusters.next(DayOfWeek.MONDAY));
        LocalDate semaineAu = semaineDu.plusDays(6);

        List<Conge> conges = conges();
        Map<UUID, BigDecimal> pris = prisAnnuels(annee);
        Map<UUID, BigDecimal> acquis = acquis(annee);

        // Demandes à valider, la plus ancienne en premier.
        List<Conge> enAttente = conges.stream().filter(Conge::aValider)
                .sorted(java.util.Comparator.comparing(Conge::creeLe, java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder())))
                .toList();
        Map<UUID, LocalDate> finsContrat = finsContrat();
        List<DemandeAValider> demandes = new ArrayList<>();
        for (Conge d : enAttente) {
            BigDecimal soldeApres = null;
            if ("ANNUEL".equals(d.type()) && d.debut().getYear() == annee) {
                soldeApres = acquis.getOrDefault(d.employeId(), ACQUIS_PAR_DEFAUT)
                        .subtract(pris.getOrDefault(d.employeId(), BigDecimal.ZERO))
                        .subtract(BigDecimal.valueOf(d.nbJours()));
            }
            List<String> chevauchements = conges.stream()
                    .filter(x -> !x.employeId().equals(d.employeId()))
                    .filter(x -> x.couvre(d.debut(), d.fin()))
                    .map(x -> (nonVide(x.prenom()) + " " + nonVide(x.nom())).trim())
                    .distinct().toList();
            LocalDate finContrat = finsContrat.get(d.employeId());
            LocalDate finContratAvantRetour = finContrat != null && finContrat.isBefore(d.fin().plusDays(1))
                    ? finContrat : null;
            demandes.add(new DemandeAValider(d.id(), d.employeId(), d.nom(), d.prenom(), d.poste(), d.type(),
                    d.debut(), d.fin(), d.nbJours(), soldeApres, chevauchements, finContratAvantRetour,
                    user != null && circuits.peutDecider(user, TypeCircuit.CONGE, d.id())));
        }
        Integer plusAncienne = enAttente.isEmpty() || enAttente.get(0).creeLe() == null ? null
                : (int) ChronoUnit.DAYS.between(enAttente.get(0).creeLe().toLocalDate(), aujourdhui);

        // Absences de la semaine prochaine (approuvées ou à valider), par personne.
        List<Conge> semaine = conges.stream().filter(c -> c.couvre(semaineDu, semaineAu)).toList();
        Set<UUID> absents = new java.util.HashSet<>();
        Set<UUID> absentsAValider = new java.util.HashSet<>();
        for (Conge c : semaine) {
            absents.add(c.employeId());
        }
        for (Conge c : semaine) {
            boolean aussiApprouve = semaine.stream().anyMatch(x -> x.employeId().equals(c.employeId()) && !x.aValider());
            if (c.aValider() && !aussiApprouve) {
                absentsAValider.add(c.employeId());
            }
        }

        List<SoldeEmploye> soldes = soldes(annee, aujourdhui, acquis, pris, conges);
        BigDecimal restants = soldes.stream().map(SoldeEmploye::restant).reduce(BigDecimal.ZERO, BigDecimal::add);
        int a15 = (int) soldes.stream().filter(s -> s.restant().compareTo(SEUIL_RESTANT) >= 0).count();

        EffectifRH.Effectif eff = effectif.effectif(aujourdhui);
        KpiConges kpi = new KpiConges(enAttente.size(), plusAncienne, eff.enConge(), eff.actifs(),
                semaineDu, semaineAu, absents.size(), absentsAValider.size(), restants, a15);

        return new CongesTableau(aujourdhui, annee, kpi, demandes,
                calendrier(affiche, debutMois, finMois, conges), soldes);
    }

    private Calendrier calendrier(YearMonth mois, LocalDate du, LocalDate au, List<Conge> conges) {
        Set<LocalDate> feries = calendrier.feries(du, au);
        List<JourCalendrier> jours = new ArrayList<>();
        for (LocalDate j = du; !j.isAfter(au); j = j.plusDays(1)) {
            jours.add(new JourCalendrier(j, CalendrierConges.weekEnd(j), feries.contains(j)));
        }
        Map<UUID, LigneCalendrier> lignes = new LinkedHashMap<>();
        conges.stream().filter(c -> c.couvre(du, au))
                .sorted(java.util.Comparator.comparing(Conge::debut).thenComparing(c -> nonVide(c.nom())))
                .forEach(c -> lignes.computeIfAbsent(c.employeId(),
                        k -> new LigneCalendrier(c.employeId(), c.nom(), c.prenom(), new ArrayList<>()))
                        .absences().add(new Absence(c.id(), c.type(), c.debut(), c.fin(), c.aValider())));
        return new Calendrier(mois.getYear(), mois.getMonthValue(), jours, List.copyOf(lignes.values()));
    }

    @SuppressWarnings("unchecked")
    private List<SoldeEmploye> soldes(int annee, LocalDate aujourdhui, Map<UUID, BigDecimal> acquis,
                                      Map<UUID, BigDecimal> pris, List<Conge> conges) {
        List<Object[]> actifs = em.createNativeQuery(
                "select e.id, e.nom, e.prenom, coalesce(e.departement, e.service) from employes e "
                + "where e.is_deleted = false and cast(e.statut as text) = 'ACTIF'").getResultList();
        List<SoldeEmploye> soldes = new ArrayList<>();
        List<String> services = new ArrayList<>();
        for (Object[] e : actifs) {
            UUID id = uuid(e[0]);
            BigDecimal a = acquis.getOrDefault(id, ACQUIS_PAR_DEFAUT);
            BigDecimal p = pris.getOrDefault(id, BigDecimal.ZERO);
            Conge prochain = conges.stream()
                    .filter(c -> c.employeId().equals(id) && c.debut().isAfter(aujourdhui))
                    .min(java.util.Comparator.comparing(Conge::debut)).orElse(null);
            soldes.add(new SoldeEmploye(id, texte(e[1]), texte(e[2]), a, p, a.subtract(p),
                    prochain == null ? null : prochain.debut(), prochain != null && prochain.aValider()));
            services.add(texte(e[3]));
        }
        List<Integer> ordre = new ArrayList<>();
        for (int i = 0; i < soldes.size(); i++) {
            ordre.add(i);
        }
        ordre.sort(java.util.Comparator.comparingInt((Integer i) -> RhEmployesService.rangService(services.get(i)))
                .thenComparing(i -> nonVide(soldes.get(i).nom()), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(i -> nonVide(soldes.get(i).prenom()), String.CASE_INSENSITIVE_ORDER));
        return ordre.stream().map(soldes::get).toList();
    }

    /** Congés approuvés ou à valider des fiches actives (les refusés et annulés n'apparaissent pas). */
    @SuppressWarnings("unchecked")
    private List<Conge> conges() {
        List<Object[]> lignes = em.createNativeQuery(
                "select dc.id, e.id, e.nom, e.prenom, e.poste, cast(dc.type_conge as text), dc.date_debut, dc.date_fin, "
                + "coalesce(dc.nb_jours, 0), cast(dc.statut as text), dc.created_at "
                + "from demandes_conge dc join employes e on e.id = dc.employe_id "
                + "where dc.is_deleted = false and e.is_deleted = false and cast(e.statut as text) = 'ACTIF' "
                + "and cast(dc.statut as text) in ('APPROUVE', 'EN_ATTENTE', 'VALIDE_RH')")
                .getResultList();
        return lignes.stream().map(l -> new Conge(uuid(l[0]), uuid(l[1]), texte(l[2]), texte(l[3]), texte(l[4]),
                texte(l[5]), jour(l[6]), jour(l[7]), entier(l[8]), texte(l[9]), instant(l[10]))).toList();
    }

    @SuppressWarnings("unchecked")
    private Map<UUID, BigDecimal> prisAnnuels(int annee) {
        List<Object[]> lignes = em.createNativeQuery(
                "select employe_id, sum(nb_jours) from demandes_conge where is_deleted = false "
                + "and cast(statut as text) = 'APPROUVE' and cast(type_conge as text) = 'ANNUEL' "
                + "and extract(year from date_debut) = :annee group by employe_id")
                .setParameter("annee", annee).getResultList();
        Map<UUID, BigDecimal> map = new HashMap<>();
        lignes.forEach(l -> map.put(uuid(l[0]), dec(l[1])));
        return map;
    }

    @SuppressWarnings("unchecked")
    private Map<UUID, BigDecimal> acquis(int annee) {
        List<Object[]> lignes = em.createNativeQuery("select employe_id, acquis from soldes_conges where annee = :annee")
                .setParameter("annee", annee).getResultList();
        Map<UUID, BigDecimal> map = new HashMap<>();
        lignes.forEach(l -> map.put(uuid(l[0]), dec(l[1])));
        return map;
    }

    /** Fin du contrat actif de chaque employé (vide pour un CDI). */
    @SuppressWarnings("unchecked")
    private Map<UUID, LocalDate> finsContrat() {
        List<Object[]> lignes = em.createNativeQuery(
                "select employe_id, max(date_fin) from contrats where is_deleted = false "
                + "and cast(statut as text) = 'ACTIF' and date_fin is not null group by employe_id").getResultList();
        Map<UUID, LocalDate> map = new HashMap<>();
        lignes.forEach(l -> map.put(uuid(l[0]), jour(l[1])));
        return map;
    }

    private static String nonVide(String s) {
        return s == null ? "" : s;
    }

    /** Jours ouvrés d'une période (aperçu du formulaire de saisie). */
    public int joursOuvres(LocalDate debut, LocalDate fin) {
        return calendrier.joursOuvres(debut, fin);
    }
}
