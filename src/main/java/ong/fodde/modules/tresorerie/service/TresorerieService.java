package ong.fodde.modules.tresorerie.service;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import ong.fodde.modules.tresorerie.dto.TresorerieDtos.CompteTresorerie;
import ong.fodde.modules.tresorerie.dto.TresorerieDtos.FluxMois;
import ong.fodde.modules.tresorerie.dto.TresorerieDtos.Mouvement;
import ong.fodde.modules.tresorerie.dto.TresorerieDtos.Prevision;
import ong.fodde.modules.tresorerie.dto.TresorerieDtos.Semaine;
import ong.fodde.modules.tresorerie.dto.TresorerieDtos.SoldeMois;
import ong.fodde.modules.tresorerie.dto.TresorerieDtos.Tresorerie;

/**
 * Trésorerie de la RAF, lue en base (docs/sql/2026-12-15_tresorerie.sql et 2026-12-18_tresorerie_mouvements.sql).
 * Solde d'un compte = son dernier relevé. Prévision à 30 jours, par semaine à partir du lundi de la semaine en cours :
 * entrées = décaissements de convention ATTENDU ; sorties = appels de fonds VALIDE sans mouvement de sortie
 * + salaires des contrats actifs au jour de paie ; une date dépassée compte dans la première semaine.
 */
@Service
@Transactional(readOnly = true)
public class TresorerieService {

    static final int SEMAINES = 4;
    static final String SEUIL = "seuil_alerte_tresorerie";
    static final String JOUR_PAIE = "jour_paie";

    private final EntityManager em;

    public TresorerieService(EntityManager em) {
        this.em = em;
    }

    public Tresorerie tresorerie(LocalDate aujourdhui) {
        int annee = aujourdhui.getYear();
        List<CompteTresorerie> comptes = comptes();
        return new Tresorerie(annee, comptes, evolution(comptes, aujourdhui), flux(annee), prevision(comptes, aujourdhui));
    }

    // ── Comptes ─────────────────────────────────────────────────────────────

    @SuppressWarnings("unchecked")
    private List<CompteTresorerie> comptes() {
        List<Object[]> lignes = em.createNativeQuery(
                "select c.id, c.nom_court, c.type, c.bailleur_id, c.banque, r.solde, r.solde_comptable, "
                + "(select max(rt.date_rapprochement) from releves_tresorerie rt where rt.compte_id = c.id and rt.rapproche), "
                + "c.plafond from comptes_tresorerie c "
                + "left join lateral (select rt.solde, rt.solde_comptable from releves_tresorerie rt where rt.compte_id = c.id "
                + "order by rt.date_releve desc, rt.created_at desc limit 1) r on true "
                + "where c.actif = true order by c.ordre_affichage, c.nom_court").getResultList();
        return lignes.stream().map(r -> {
            BigDecimal solde = dec(r[5]);
            BigDecimal comptable = dec(r[6]);
            BigDecimal ecart = solde == null || comptable == null ? null : solde.subtract(comptable);
            if (ecart != null && ecart.signum() == 0) {
                ecart = null;
            }
            String type = "CAISSE".equals(r[2]) ? "CAISSE" : r[3] == null ? "COURANT" : "PROJET";
            return new CompteTresorerie(uuid(r[0]), (String) r[1], type, (String) r[4], solde, jour(r[7]), ecart, dec(r[8]));
        }).toList();
    }

    // ── Évolution des soldes ────────────────────────────────────────────────

    /** Pour chaque mois écoulé de l'année : dernier relevé de chaque compte à la fin du mois ; mois à venir : vide. */
    @SuppressWarnings("unchecked")
    private List<SoldeMois> evolution(List<CompteTresorerie> comptes, LocalDate aujourdhui) {
        int annee = aujourdhui.getYear();
        List<Object[]> releves = em.createNativeQuery(
                "select rt.compte_id, rt.date_releve, rt.solde from releves_tresorerie rt "
                + "join comptes_tresorerie c on c.id = rt.compte_id where c.actif = true and rt.date_releve <= :fin "
                + "order by rt.date_releve, rt.created_at")
                .setParameter("fin", LocalDate.of(annee, 12, 31)).getResultList();
        List<SoldeMois> mois = new ArrayList<>();
        for (int m = 1; m <= 12; m++) {
            if (m > aujourdhui.getMonthValue()) {
                mois.add(new SoldeMois(m, null, Collections.nCopies(comptes.size(), null)));
                continue;
            }
            LocalDate finMois = YearMonth.of(annee, m).atEndOfMonth();
            Map<UUID, BigDecimal> dernier = new HashMap<>();
            for (Object[] r : releves) {
                if (!jour(r[1]).isAfter(finMois)) {
                    dernier.put(uuid(r[0]), dec(r[2]));
                }
            }
            List<BigDecimal> parCompte = comptes.stream().map(c -> dernier.get(c.id())).toList();
            BigDecimal total = parCompte.stream().filter(Objects::nonNull).reduce(BigDecimal::add).orElse(null);
            mois.add(new SoldeMois(m, total, parCompte));
        }
        return mois;
    }

    // ── Entrées et sorties par mois ─────────────────────────────────────────

    @SuppressWarnings("unchecked")
    private List<FluxMois> flux(int annee) {
        List<Object[]> lignes = em.createNativeQuery(
                "select extract(month from m.date_mouvement), coalesce(sum(m.entree), 0), coalesce(sum(m.sortie), 0) "
                + "from mouvements_tresorerie m join comptes_tresorerie c on c.id = m.compte_id "
                + "where m.is_deleted = false and c.actif = true and m.mouvement_lie_id is null "
                + "and extract(year from m.date_mouvement) = :annee group by 1")
                .setParameter("annee", annee).getResultList();
        Map<Integer, Object[]> parMois = new HashMap<>();
        lignes.forEach(r -> parMois.put(((Number) r[0]).intValue(), r));
        List<FluxMois> flux = new ArrayList<>();
        for (int m = 1; m <= 12; m++) {
            Object[] r = parMois.get(m);
            flux.add(r == null ? new FluxMois(m, null, null) : new FluxMois(m, dec(r[1]), dec(r[2])));
        }
        return flux;
    }

    // ── Prévision à 30 jours ────────────────────────────────────────────────

    @SuppressWarnings("unchecked")
    private Prevision prevision(List<CompteTresorerie> comptes, LocalDate aujourdhui) {
        LocalDate lundi = aujourdhui.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate fin = lundi.plusWeeks(SEMAINES).minusDays(1);
        BigDecimal[] entrees = zeros();
        BigDecimal[] sorties = zeros();

        List<Object[]> tranches = em.createNativeQuery(
                "select d.date_prevue, d.montant from decaissements d join financements f on f.id = d.financement_id "
                + "where f.is_deleted = false and d.statut = 'ATTENDU' and d.date_prevue <= :fin")
                .setParameter("fin", fin).getResultList();
        tranches.forEach(r -> ajouter(entrees, semaine(lundi, jour(r[0])), dec(r[1])));

        List<Object[]> appels = em.createNativeQuery(
                "select a.date_decaissement_prevue, a.montant from appels_fonds a "
                + "where a.is_deleted = false and a.statut = 'VALIDE' and a.date_decaissement_prevue <= :fin "
                + "and not exists (select 1 from mouvements_tresorerie m where m.appel_fonds_id = a.id "
                + "and m.is_deleted = false and m.sortie is not null)")
                .setParameter("fin", fin).getResultList();
        appels.forEach(r -> ajouter(sorties, semaine(lundi, jour(r[0])), dec(r[1])));

        Integer jourPaie = entier(parametre(JOUR_PAIE));
        if (jourPaie != null) {
            for (LocalDate paie : datesPaie(lundi, fin, jourPaie)) {
                BigDecimal salaires = dec(em.createNativeQuery(
                        "select sum(c.salaire_base) from contrats c where c.is_deleted = false "
                        + "and cast(c.statut as text) = 'ACTIF' and (c.date_debut is null or c.date_debut <= :paie) "
                        + "and (c.date_fin is null or c.date_fin >= :paie)")
                        .setParameter("paie", paie).getSingleResult());
                ajouter(sorties, semaine(lundi, paie), salaires);
            }
        }

        BigDecimal soldeActuel = comptes.stream().map(CompteTresorerie::solde).filter(Objects::nonNull)
                .reduce(BigDecimal::add).orElse(null);
        List<Semaine> semaines = new ArrayList<>();
        BigDecimal solde = soldeActuel;
        for (int i = 0; i < SEMAINES; i++) {
            solde = solde == null ? null : solde.add(entrees[i]).subtract(sorties[i]);
            semaines.add(new Semaine(lundi.plusWeeks(i), lundi.plusWeeks(i).plusDays(6), entrees[i], sorties[i], solde));
        }
        String seuil = parametre(SEUIL);
        return new Prevision(soldeActuel, seuil == null ? null : new BigDecimal(seuil), semaines);
    }

    /** Index de la semaine (0 à SEMAINES - 1) d'une date ; une date antérieure au lundi compte dans la première. */
    static int semaine(LocalDate lundi, LocalDate date) {
        if (date == null) {
            return -1;
        }
        long jours = ChronoUnit.DAYS.between(lundi, date);
        if (jours < 0) {
            return 0;
        }
        int index = (int) (jours / 7);
        return index < SEMAINES ? index : -1;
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

    // ── Mouvements d'un compte ──────────────────────────────────────────────

    @SuppressWarnings("unchecked")
    public List<Mouvement> mouvements(UUID compteId, LocalDate du, LocalDate au) {
        List<Object[]> lignes = em.createNativeQuery(
                "select m.id, m.date_mouvement, m.libelle, p.titre, m.entree, m.sortie, m.statut_rapprochement "
                + "from mouvements_tresorerie m left join projets p on p.id = m.projet_id "
                + "where m.is_deleted = false and m.compte_id = :compte "
                + "and m.date_mouvement >= :du and m.date_mouvement <= :au "
                + "order by m.date_mouvement desc, m.created_at desc")
                .setParameter("compte", compteId).setParameter("du", du).setParameter("au", au).getResultList();
        return lignes.stream().map(r -> new Mouvement(uuid(r[0]), jour(r[1]), (String) r[2], (String) r[3],
                dec(r[4]), dec(r[5]), (String) r[6])).toList();
    }

    // ── Outils ──────────────────────────────────────────────────────────────

    @SuppressWarnings("unchecked")
    private String parametre(String cle) {
        List<Object> valeurs = em.createNativeQuery("select valeur from parametres_financiers where cle = :cle")
                .setParameter("cle", cle).getResultList();
        return valeurs.isEmpty() || valeurs.get(0) == null ? null : valeurs.get(0).toString();
    }

    private static BigDecimal[] zeros() {
        BigDecimal[] t = new BigDecimal[SEMAINES];
        java.util.Arrays.fill(t, BigDecimal.ZERO);
        return t;
    }

    private static void ajouter(BigDecimal[] semaines, int index, BigDecimal montant) {
        if (index >= 0 && montant != null) {
            semaines[index] = semaines[index].add(montant);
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
