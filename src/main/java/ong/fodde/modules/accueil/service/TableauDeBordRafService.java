package ong.fodde.modules.accueil.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import ong.fodde.modules.accueil.dto.TableauDeBordRafDtos.Alerte;
import ong.fodde.modules.accueil.dto.TableauDeBordRafDtos.Avances;
import ong.fodde.modules.accueil.dto.TableauDeBordRafDtos.Compte;
import ong.fodde.modules.accueil.dto.TableauDeBordRafDtos.ContratsEnFin;
import ong.fodde.modules.accueil.dto.TableauDeBordRafDtos.Effectif;
import ong.fodde.modules.accueil.dto.TableauDeBordRafDtos.FondsBailleur;
import ong.fodde.modules.accueil.dto.TableauDeBordRafDtos.TableauDeBordRaf;
import ong.fodde.modules.accueil.dto.TableauDeBordRafDtos.Tresorerie;
import ong.fodde.modules.financier.dto.SuiviBudgetaireDtos.BudgetProjetLigne;
import ong.fodde.modules.financier.service.SuiviBudgetaireService;

/** Données du tableau de bord de la RAF, lues en base (aucune valeur codée en dur). */
@Service
@Transactional(readOnly = true)
public class TableauDeBordRafService {

    private static final DateTimeFormatter JOUR = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter JOUR_MOIS = DateTimeFormatter.ofPattern("dd/MM");
    /** Écart (en points) entre consommé et avancement au-delà duquel le budget est en alerte. */
    private static final int ECART_ALERTE = 20;
    private static final int HORIZON_JOURS = 60;
    private static final int MAX_ALERTES = 5;

    private final EntityManager em;
    private final SuiviBudgetaireService suiviBudgetaire;

    public TableauDeBordRafService(EntityManager em, SuiviBudgetaireService suiviBudgetaire) {
        this.em = em;
        this.suiviBudgetaire = suiviBudgetaire;
    }

    public TableauDeBordRaf tableau(Integer anneeDemandee) {
        LocalDate aujourdhui = LocalDate.now();
        int annee = anneeDemandee == null ? aujourdhui.getYear() : anneeDemandee;
        ContratsEnFin contrats = contrats(aujourdhui);
        List<Alerte> alertes = new ArrayList<>();
        alertes.addAll(tranches(aujourdhui));
        alertes.addAll(rapports(aujourdhui));
        alertes.addAll(budgets());
        alertes.addAll(avancesAnciennes(aujourdhui));
        if (contrats.nombre() > 0) {
            int jours = (int) ChronoUnit.DAYS.between(aujourdhui, contrats.jusquAu());
            alertes.add(new Alerte("CONTRAT", contrats.nombre() + (contrats.nombre() > 1
                    ? " contrats arrivent à échéance avant le " : " contrat arrive à échéance avant le ")
                    + JOUR_MOIS.format(contrats.jusquAu()), String.join(", ", contrats.noms()), jours));
        }
        List<Alerte> triees = alertes.stream().sorted(Comparator.comparingInt(Alerte::urgence)).limit(MAX_ALERTES).toList();
        return new TableauDeBordRaf(annee, tresorerie(),
                parMois("select extract(month from d.date_depense), sum(d.montant) from depenses d "
                        + "where d.is_deleted = false and cast(d.statut as text) = 'VALIDEE' "
                        + "and extract(year from d.date_depense) = :annee group by 1", annee),
                parMois("select extract(month from a.date_prevu_debut), sum(l.montant) from sous_activite_lignes l "
                        + "join activites a on a.id = l.activite_id where l.is_deleted = false and a.is_deleted = false "
                        + "and a.parent_id is not null and coalesce(cast(a.statut_validation as text), '') <> 'RENVOYEE' "
                        + "and extract(year from a.date_prevu_debut) = :annee group by 1", annee),
                contrats, avances(aujourdhui), triees, fonds(), effectif(aujourdhui));
    }

    // ── Trésorerie ──────────────────────────────────────────────────────────

    /**
     * Solde d'un compte = son dernier relevé ; disponible = somme des derniers relevés des comptes
     * actifs (null si aucun relevé) ; dernier rapprochement = date la plus récente parmi les relevés rapprochés.
     */
    @SuppressWarnings("unchecked")
    private Tresorerie tresorerie() {
        List<Object[]> lignes = em.createNativeQuery(
                "select c.nom_court, r.solde from comptes_tresorerie c "
                + "left join lateral (select rt.solde from releves_tresorerie rt where rt.compte_id = c.id "
                + "order by rt.date_releve desc, rt.created_at desc limit 1) r on true "
                + "where c.actif = true order by r.solde desc nulls last, c.nom_court").getResultList();
        List<Compte> comptes = lignes.stream().map(r -> new Compte((String) r[0], dec(r[1]))).toList();
        BigDecimal disponible = comptes.stream().map(Compte::solde).filter(java.util.Objects::nonNull)
                .reduce(BigDecimal::add).orElse(null);
        LocalDate rapprochement = jour(em.createNativeQuery(
                "select max(rt.date_rapprochement) from releves_tresorerie rt where rt.rapproche = true")
                .getSingleResult());
        return new Tresorerie(disponible, comptes.size(), comptes, rapprochement);
    }

    // ── Dépenses par mois ───────────────────────────────────────────────────

    @SuppressWarnings("unchecked")
    private List<BigDecimal> parMois(String sql, int annee) {
        List<Object[]> lignes = em.createNativeQuery(sql).setParameter("annee", annee).getResultList();
        List<BigDecimal> mois = new ArrayList<>(java.util.Collections.nCopies(12, null));
        for (Object[] r : lignes) {
            if (r[0] != null) {
                mois.set(((Number) r[0]).intValue() - 1, dec(r[1]));
            }
        }
        return mois;
    }

    // ── Contrats, avances, effectif, fonds ──────────────────────────────────

    @SuppressWarnings("unchecked")
    private ContratsEnFin contrats(LocalDate aujourdhui) {
        List<Object[]> lignes = em.createNativeQuery(
                "select trim(coalesce(e.prenom, '') || ' ' || coalesce(e.nom, '')), c.date_fin from contrats c "
                + "join employes e on e.id = c.employe_id where c.is_deleted = false and e.is_deleted = false "
                + "and cast(c.statut as text) = 'ACTIF' and c.date_fin between :debut and :fin order by c.date_fin")
                .setParameter("debut", aujourdhui).setParameter("fin", aujourdhui.plusDays(30)).getResultList();
        LocalDate jusquAu = lignes.isEmpty() ? null : jour(lignes.get(lignes.size() - 1)[1]);
        return new ContratsEnFin(lignes.size(), lignes.stream().map(r -> (String) r[0]).toList(), jusquAu);
    }

    private Avances avances(LocalDate aujourdhui) {
        Object[] r = (Object[]) em.createNativeQuery(
                "select count(*), sum(av.montant - coalesce(av.montant_justifie, 0)), "
                + "sum(case when av.date_octroi < :limite then av.montant - coalesce(av.montant_justifie, 0) else 0 end) "
                + "from avances av where av.is_deleted = false and cast(av.statut as text) <> 'SOLDEE'")
                .setParameter("limite", aujourdhui.minusDays(30)).getSingleResult();
        if (((Number) r[0]).longValue() == 0) {
            return new Avances(BigDecimal.ZERO, BigDecimal.ZERO);
        }
        return new Avances(dec(r[1]), dec(r[2]));
    }

    private Effectif effectif(LocalDate aujourdhui) {
        Number actifs = (Number) em.createNativeQuery(
                "select count(*) from employes where is_deleted = false and cast(statut as text) = 'ACTIF'")
                .getSingleResult();
        Number enConge = (Number) em.createNativeQuery(
                "select count(distinct dc.employe_id) from demandes_conge dc join employes e on e.id = dc.employe_id "
                + "where dc.is_deleted = false and e.is_deleted = false and cast(e.statut as text) = 'ACTIF' "
                + "and cast(dc.statut as text) = 'APPROUVE' and :jour between dc.date_debut and dc.date_fin")
                .setParameter("jour", aujourdhui).getSingleResult();
        return new Effectif(actifs.intValue() - enConge.intValue(), enConge.intValue());
    }

    @SuppressWarnings("unchecked")
    private List<FondsBailleur> fonds() {
        List<Object[]> lignes = em.createNativeQuery(
                "select coalesce(b.sigle, b.nom), sum(f.montant_accorde) from financements f "
                + "join bailleurs b on b.id = f.bailleur_id where f.is_deleted = false and f.montant_accorde > 0 "
                + "group by 1 order by 2 desc").getResultList();
        return lignes.stream().map(r -> new FondsBailleur((String) r[0], dec(r[1]))).toList();
    }

    // ── Alertes ─────────────────────────────────────────────────────────────

    @SuppressWarnings("unchecked")
    private List<Alerte> tranches(LocalDate aujourdhui) {
        List<Object[]> lignes = em.createNativeQuery(
                "select t.numero, coalesce(b.sigle, b.nom), p.code, t.montant, t.date_prevue from programme_tranches t "
                + "join programmes p on p.id = t.programme_id left join bailleurs b on b.id = t.bailleur_id "
                + "where t.recue = false and t.date_prevue <= :horizon order by t.date_prevue")
                .setParameter("horizon", aujourdhui.plusDays(HORIZON_JOURS)).getResultList();
        return lignes.stream().map(r -> {
            LocalDate prevue = jour(r[4]);
            int jours = (int) ChronoUnit.DAYS.between(aujourdhui, prevue);
            String texte = "Tranche " + r[0] + " " + (r[1] == null ? "" : r[1] + " ") + r[2] + " · "
                    + millions(dec(r[3])) + " attendus";
            return new Alerte("TRANCHE", texte, "Prévue le " + JOUR.format(prevue) + " · " + delai(jours), jours);
        }).toList();
    }

    @SuppressWarnings("unchecked")
    private List<Alerte> rapports(LocalDate aujourdhui) {
        List<Object[]> lignes = em.createNativeQuery(
                "select r.libelle, coalesce(b.sigle, b.nom), r.echeance from programme_rapports_bailleur r "
                + "left join bailleurs b on b.id = r.bailleur_id "
                + "where coalesce(r.statut, 'A_PRODUIRE') = 'A_PRODUIRE' and r.echeance is not null and r.echeance <= :horizon "
                + "order by r.echeance")
                .setParameter("horizon", aujourdhui.plusDays(HORIZON_JOURS)).getResultList();
        return lignes.stream().map(r -> {
            LocalDate echeance = jour(r[2]);
            return new Alerte("RAPPORT", r[0] + (r[1] == null ? "" : " · " + r[1]), "Dû le " + JOUR.format(echeance),
                    (int) ChronoUnit.DAYS.between(aujourdhui, echeance));
        }).toList();
    }

    /** Projets dont la consommation dépasse l'avancement réel de plus de 20 points. */
    private List<Alerte> budgets() {
        List<Alerte> alertes = new ArrayList<>();
        for (BudgetProjetLigne p : suiviBudgetaire.lister(null)) {
            if (p.budget() == null || p.budget().signum() <= 0 || p.depense() == null || p.avancement() == null) {
                continue;
            }
            int consomme = p.depense().multiply(BigDecimal.valueOf(100)).divide(p.budget(), 0, RoundingMode.HALF_UP).intValue();
            int avancement = p.avancement().setScale(0, RoundingMode.HALF_UP).intValue();
            int ecart = consomme - avancement;
            if (ecart > ECART_ALERTE) {
                alertes.add(new Alerte("BUDGET", p.titre() + " : " + consomme + " % consommé pour " + avancement
                        + " % d'avancement", "Écart de " + ecart + " points", 0));
            }
        }
        return alertes;
    }

    @SuppressWarnings("unchecked")
    private List<Alerte> avancesAnciennes(LocalDate aujourdhui) {
        List<Object[]> lignes = em.createNativeQuery(
                "select coalesce(sa.code, p.code), av.montant - coalesce(av.montant_justifie, 0), "
                + "coalesce(trim(u.prenom || ' ' || u.nom), trim(e.prenom || ' ' || e.nom)), av.date_octroi "
                + "from avances av left join projets p on p.id = av.projet_id "
                + "left join activites sa on sa.id = av.sous_activite_id "
                + "left join users u on u.id = av.beneficiaire_id left join employes e on e.id = av.beneficiaire_id "
                + "where av.is_deleted = false and cast(av.statut as text) <> 'SOLDEE' "
                + "and av.montant > coalesce(av.montant_justifie, 0) and av.date_octroi < :limite order by av.date_octroi")
                .setParameter("limite", aujourdhui.minusDays(30)).getResultList();
        return lignes.stream().map(r -> {
            int depuis = (int) ChronoUnit.DAYS.between(jour(r[3]), aujourdhui);
            String texte = (r[0] == null ? "Avance" : r[0]) + " · " + francs(dec(r[1])) + " non justifiés"
                    + (r[2] == null ? "" : " · " + r[2]);
            return new Alerte("AVANCE", texte, "Depuis " + depuis + " jours", 30 - depuis);
        }).toList();
    }

    // ── Outils ──────────────────────────────────────────────────────────────

    private static String delai(int jours) {
        if (jours == 0) {
            return "aujourd'hui";
        }
        return jours > 0 ? "dans " + jours + " jour" + (jours > 1 ? "s" : "")
                : "en retard de " + (-jours) + " jour" + (jours < -1 ? "s" : "");
    }

    /** « 60,0 M ». */
    static String millions(BigDecimal montant) {
        if (montant == null) {
            return "-";
        }
        DecimalFormat f = new DecimalFormat("#,##0.0", DecimalFormatSymbols.getInstance(Locale.FRANCE));
        return f.format(montant.divide(BigDecimal.valueOf(1_000_000), 1, RoundingMode.HALF_UP)).replace('\u202f', ' ').replace('\u00a0', ' ') + " M";
    }

    /** « 450 000 F ». */
    static String francs(BigDecimal montant) {
        if (montant == null) {
            return "-";
        }
        DecimalFormat f = new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(Locale.FRANCE));
        return f.format(montant.setScale(0, RoundingMode.HALF_UP)).replace('\u202f', ' ').replace('\u00a0', ' ') + " F";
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
