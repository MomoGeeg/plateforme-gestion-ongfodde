package ong.fodde.modules.tresorerie.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import ong.fodde.modules.tresorerie.dto.TresorerieDtos.CompteTresorerie;
import ong.fodde.modules.tresorerie.dto.TresorerieDtos.LignePlan;
import ong.fodde.modules.tresorerie.dto.TresorerieDtos.Periode;
import ong.fodde.modules.tresorerie.dto.TresorerieDtos.PlanTresorerie;
import ong.fodde.modules.tresorerie.dto.TresorerieDtos.Tranche;

/**
 * Plan de trésorerie : du jour jusqu'à la fin du 3e mois (mois en cours compris), par mois ou par semaine.
 * Entrées : tranches de convention ATTENDU (une ligne par bailleur).
 * Sorties :
 *   Salaires                  : salaire_base des contrats actifs à chaque jour de paie (parametres_financiers.jour_paie) ;
 *   Appels de fonds validés   : lignes non payées des appels VALIDE ou DECAISSE_PARTIEL (anciens appels sans
 *                               lignes : montant entier tant qu'aucune sortie n'est liée) ;
 *   Sous-activités planifiées : sous-activités VALIDEE_RAF non réalisées, absentes de tout appel de fonds
 *                               (sinon déjà comptées dans les appels de fonds), montant = somme de leurs lignes ;
 *   Fonctionnement            : previsions_fonctionnement, mois entier ; par semaine, réparti au prorata des jours.
 * Une date dépassée compte dans la première période ; une date après la dernière période sort du plan.
 */
@Service
@Transactional(readOnly = true)
public class PlanTresorerieService {

    public static final String MOIS = "MOIS";
    public static final String SEMAINE = "SEMAINE";
    static final int NB_MOIS = 3;
    static final String SEUIL = "seuil_alerte_tresorerie";
    static final String JOUR_PAIE = "jour_paie";

    private final EntityManager em;
    private final TresorerieService tresorerie;

    public PlanTresorerieService(EntityManager em, TresorerieService tresorerie) {
        this.em = em;
        this.tresorerie = tresorerie;
    }

    @SuppressWarnings("unchecked")
    public PlanTresorerie plan(LocalDate aujourdhui, String vue) {
        String v = SEMAINE.equals(vue) ? SEMAINE : MOIS;
        List<Periode> periodes = periodes(aujourdhui, v);
        LocalDate fin = periodes.get(periodes.size() - 1).fin();
        int n = periodes.size();

        // Entrées : tranches attendues.
        List<Object[]> lignesTranches = em.createNativeQuery(
                "select d.id, coalesce(b.sigle, b.nom), d.montant, d.date_prevue from decaissements d "
                + "join financements f on f.id = d.financement_id join bailleurs b on b.id = f.bailleur_id "
                + "where f.is_deleted = false and d.statut = 'ATTENDU' and d.date_prevue <= :fin "
                + "order by d.date_prevue, b.sigle")
                .setParameter("fin", fin).getResultList();
        List<Tranche> tranches = lignesTranches.stream()
                .map(r -> new Tranche(uuid(r[0]), (String) r[1], dec(r[2]), jour(r[3]))).toList();
        Map<String, BigDecimal[]> parBailleur = new LinkedHashMap<>();
        for (Tranche t : tranches) {
            ajouter(parBailleur.computeIfAbsent(t.bailleur(), k -> zeros(n)), index(periodes, t.date()), t.montant());
        }
        List<LignePlan> entrees = parBailleur.entrySet().stream()
                .sorted(Comparator.comparing((Map.Entry<String, BigDecimal[]> e) -> somme(e.getValue())).reversed()
                        .thenComparing(Map.Entry::getKey))
                .map(e -> new LignePlan(e.getKey(), e.getKey(), Arrays.asList(e.getValue()))).toList();

        // Salaires.
        BigDecimal[] salaires = zeros(n);
        Integer jourPaie = entier(parametre(JOUR_PAIE));
        if (jourPaie != null) {
            for (LocalDate paie : datesPaie(aujourdhui, fin, jourPaie)) {
                BigDecimal masse = dec(em.createNativeQuery(
                        "select sum(c.salaire_base) from contrats c where c.is_deleted = false "
                        + "and cast(c.statut as text) = 'ACTIF' and (c.date_debut is null or c.date_debut <= :paie) "
                        + "and (c.date_fin is null or c.date_fin >= :paie)")
                        .setParameter("paie", paie).getSingleResult());
                ajouter(salaires, index(periodes, paie), masse);
            }
        }

        // Appels de fonds validés non encore payés.
        BigDecimal[] appels = zeros(n);
        List<Object[]> lignesAppels = em.createNativeQuery(
                "select x.jour, x.reste from (select coalesce(a.date_decaissement_prevue, cast(a.valide_le as date), a.date_appel, current_date) jour, "
                + "case when a.compte_id is null then a.montant else (select coalesce(sum(l.montant), 0) from lignes_appel_fonds l "
                + "where l.appel_fonds_id = a.id and l.is_deleted = false and not exists (select 1 from decaissements_af d "
                + "where d.ligne_appel_fonds_id = l.id)) end reste from appels_fonds a "
                + "where a.is_deleted = false and a.statut in ('VALIDE', 'DECAISSE_PARTIEL') "
                + "and (a.compte_id is not null or not exists (select 1 from mouvements_tresorerie m where m.appel_fonds_id = a.id "
                + "and m.is_deleted = false and m.sortie is not null))) x where x.jour <= :fin and x.reste > 0")
                .setParameter("fin", fin).getResultList();
        lignesAppels.forEach(r -> ajouter(appels, index(periodes, jour(r[0])), dec(r[1])));

        // Sous-activités validées sans appel de fonds validé.
        BigDecimal[] sousActivites = zeros(n);
        List<Object[]> lignesSa = em.createNativeQuery(
                "select s.date_prevu_debut, sum(l.montant) from activites s "
                + "join sous_activite_lignes l on l.activite_id = s.id and l.is_deleted = false "
                + "where s.parent_id is not null and s.is_deleted = false and s.statut_validation = 'VALIDEE_RAF' "
                + "and cast(s.statut as text) <> 'REALISEE' and s.date_prevu_debut <= :fin "
                + "and not exists (select 1 from appels_fonds a where a.sous_activite_id = s.id "
                + "and a.is_deleted = false and a.statut = 'VALIDE') "
                + "and not exists (select 1 from lignes_appel_fonds l join appels_fonds a on a.id = l.appel_fonds_id "
                + "where l.origine = 'SOUS_ACTIVITE' and l.origine_id = s.id and l.is_deleted = false and a.is_deleted = false "
                + "and a.statut not in ('REJETE', 'ANNULE')) "
                + "group by s.id, s.date_prevu_debut")
                .setParameter("fin", fin).getResultList();
        lignesSa.forEach(r -> ajouter(sousActivites, index(periodes, jour(r[0])), dec(r[1])));

        // Fonctionnement.
        BigDecimal[] fonctionnement = zeros(n);
        List<Object[]> lignesFonct = em.createNativeQuery(
                "select mois, montant from previsions_fonctionnement where mois >= :debut and mois <= :fin")
                .setParameter("debut", YearMonth.from(periodes.get(0).debut()).atDay(1))
                .setParameter("fin", fin).getResultList();
        for (Object[] r : lignesFonct) {
            BigDecimal[] reparti = repartir(periodes, YearMonth.from(jour(r[0])), dec(r[1]));
            for (int i = 0; i < n; i++) {
                fonctionnement[i] = fonctionnement[i].add(reparti[i]);
            }
        }

        List<LignePlan> sorties = List.of(
                new LignePlan("SALAIRES", "Salaires", Arrays.asList(salaires)),
                new LignePlan("APPELS_FONDS", "Appels de fonds validés", Arrays.asList(appels)),
                new LignePlan("SOUS_ACTIVITES", "Sous-activités planifiées", Arrays.asList(sousActivites)),
                new LignePlan("FONCTIONNEMENT", "Fonctionnement", Arrays.asList(fonctionnement)));

        BigDecimal soldeActuel = tresorerie.comptes().stream().map(CompteTresorerie::solde)
                .filter(Objects::nonNull).reduce(BigDecimal::add).orElse(null);
        String seuil = parametre(SEUIL);
        return new PlanTresorerie(aujourdhui, v, soldeActuel, seuil == null ? null : new BigDecimal(seuil),
                periodes, tranches, entrees, sorties);
    }

    // ── Découpage ───────────────────────────────────────────────────────────

    /**
     * MOIS : le mois en cours (à partir d'aujourd'hui) et les deux suivants.
     * SEMAINE : du lundi de la semaine en cours jusqu'à la semaine qui contient la fin du 3e mois.
     */
    static List<Periode> periodes(LocalDate aujourdhui, String vue) {
        LocalDate fin = YearMonth.from(aujourdhui).plusMonths(NB_MOIS - 1L).atEndOfMonth();
        List<Periode> periodes = new ArrayList<>();
        if (SEMAINE.equals(vue)) {
            for (LocalDate lundi = aujourdhui.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                    !lundi.isAfter(fin); lundi = lundi.plusWeeks(1)) {
                periodes.add(new Periode(lundi, lundi.plusDays(6)));
            }
        } else {
            for (int i = 0; i < NB_MOIS; i++) {
                YearMonth m = YearMonth.from(aujourdhui).plusMonths(i);
                periodes.add(new Periode(i == 0 ? aujourdhui : m.atDay(1), m.atEndOfMonth()));
            }
        }
        return periodes;
    }

    /** Index de la période d'une date : avant la première, 0 ; après la dernière, -1. */
    static int index(List<Periode> periodes, LocalDate date) {
        if (date == null) {
            return -1;
        }
        for (int i = 0; i < periodes.size(); i++) {
            if (!date.isAfter(periodes.get(i).fin())) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Répartit le budget d'un mois sur les périodes. Si un mois est une période (vue MOIS), il y va en entier.
     * Sinon, au prorata des jours ; les jours avant la première période vont dans la première ;
     * le dernier reste d'arrondi va dans la dernière période touchée, pour que le total du mois soit exact.
     */
    static BigDecimal[] repartir(List<Periode> periodes, YearMonth mois, BigDecimal montant) {
        BigDecimal[] t = zeros(periodes.size());
        if (montant == null || montant.signum() == 0) {
            return t;
        }
        int jours = mois.lengthOfMonth();
        int[] parPeriode = new int[periodes.size()];
        for (int j = 1; j <= jours; j++) {
            int i = index(periodes, mois.atDay(j));
            if (i >= 0) {
                parPeriode[i]++;
            }
        }
        int derniere = -1;
        BigDecimal reparti = BigDecimal.ZERO;
        int joursComptes = 0;
        for (int i = 0; i < parPeriode.length; i++) {
            if (parPeriode[i] > 0) {
                t[i] = montant.multiply(BigDecimal.valueOf(parPeriode[i]))
                        .divide(BigDecimal.valueOf(jours), 0, RoundingMode.HALF_UP);
                reparti = reparti.add(t[i]);
                joursComptes += parPeriode[i];
                derniere = i;
            }
        }
        if (derniere >= 0 && joursComptes == jours) {
            t[derniere] = t[derniere].add(montant.subtract(reparti));
        }
        return t;
    }

    /** Jours de paie compris entre debut et fin : le jour donné de chaque mois, ou le dernier jour d'un mois plus court. */
    static List<LocalDate> datesPaie(LocalDate debut, LocalDate fin, int jour) {
        List<LocalDate> dates = new ArrayList<>();
        for (YearMonth m = YearMonth.from(debut); !m.isAfter(YearMonth.from(fin)); m = m.plusMonths(1)) {
            LocalDate paie = m.atDay(Math.min(jour, m.lengthOfMonth()));
            if (!paie.isBefore(debut) && !paie.isAfter(fin)) {
                dates.add(paie);
            }
        }
        return dates;
    }

    // ── Outils ──────────────────────────────────────────────────────────────

    @SuppressWarnings("unchecked")
    private String parametre(String cle) {
        List<Object> valeurs = em.createNativeQuery("select valeur from parametres_financiers where cle = :cle")
                .setParameter("cle", cle).getResultList();
        return valeurs.isEmpty() || valeurs.get(0) == null ? null : valeurs.get(0).toString();
    }

    private static BigDecimal[] zeros(int n) {
        BigDecimal[] t = new BigDecimal[n];
        Arrays.fill(t, BigDecimal.ZERO);
        return t;
    }

    private static BigDecimal somme(BigDecimal[] t) {
        return Arrays.stream(t).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static void ajouter(BigDecimal[] t, int index, BigDecimal montant) {
        if (index >= 0 && montant != null) {
            t[index] = t[index].add(montant);
        }
    }

    private static Integer entier(String valeur) {
        try {
            return valeur == null ? null : Integer.valueOf(valeur.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static UUID uuid(Object o) {
        return o == null ? null : o instanceof UUID u ? u : UUID.fromString(o.toString());
    }

    private static BigDecimal dec(Object o) {
        return o == null ? null : o instanceof BigDecimal b ? b : new BigDecimal(o.toString());
    }

    private static LocalDate jour(Object o) {
        if (o == null) {
            return null;
        }
        return o instanceof LocalDate d ? d : ((Date) o).toLocalDate();
    }
}
