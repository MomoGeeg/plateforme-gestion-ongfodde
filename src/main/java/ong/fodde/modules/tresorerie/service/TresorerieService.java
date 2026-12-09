package ong.fodde.modules.tresorerie.service;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.time.YearMonth;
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
import ong.fodde.modules.tresorerie.dto.TresorerieDtos.SoldeMois;
import ong.fodde.modules.tresorerie.dto.TresorerieDtos.Tresorerie;

/**
 * Trésorerie de la RAF, lue en base (docs/sql/2026-12-15_tresorerie.sql et 2026-12-18_tresorerie_mouvements.sql).
 * Solde d'un compte = son dernier relevé. Le plan de trésorerie est dans PlanTresorerieService.
 */
@Service
@Transactional(readOnly = true)
public class TresorerieService {

    private final EntityManager em;

    public TresorerieService(EntityManager em) {
        this.em = em;
    }

    public Tresorerie tresorerie(LocalDate aujourdhui) {
        int annee = aujourdhui.getYear();
        List<CompteTresorerie> comptes = comptes();
        return new Tresorerie(annee, comptes, evolution(comptes, aujourdhui), flux(annee));
    }

    // ── Comptes ─────────────────────────────────────────────────────────────

    @SuppressWarnings("unchecked")
    List<CompteTresorerie> comptes() {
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

    // ── Mouvements d'un compte ──────────────────────────────────────────────

    /**
     * Mouvements d'un compte sur une période.
     * sens : ENTREES ou SORTIES (sinon tous) ; rapprochement : RAPPROCHES ou NON_RAPPROCHES (sinon tous).
     */
    @SuppressWarnings("unchecked")
    public List<Mouvement> mouvements(UUID compteId, LocalDate du, LocalDate au, String sens, String rapprochement) {
        String filtres = ("ENTREES".equals(sens) ? "and m.entree is not null " : "SORTIES".equals(sens) ? "and m.sortie is not null " : "")
                + ("RAPPROCHES".equals(rapprochement) ? "and m.statut_rapprochement = 'RAPPROCHE' "
                        : "NON_RAPPROCHES".equals(rapprochement) ? "and m.statut_rapprochement <> 'RAPPROCHE' " : "");
        List<Object[]> lignes = em.createNativeQuery(
                "select m.id, m.date_mouvement, m.libelle, p.titre, m.entree, m.sortie, m.statut_rapprochement "
                + "from mouvements_tresorerie m left join projets p on p.id = m.projet_id "
                + "where m.is_deleted = false and m.compte_id = :compte "
                + "and m.date_mouvement >= :du and m.date_mouvement <= :au " + filtres
                + "order by m.date_mouvement desc, m.created_at desc")
                .setParameter("compte", compteId).setParameter("du", du).setParameter("au", au).getResultList();
        return lignes.stream().map(r -> new Mouvement(uuid(r[0]), jour(r[1]), (String) r[2], (String) r[3],
                dec(r[4]), dec(r[5]), (String) r[6])).toList();
    }

    // ── Outils ──────────────────────────────────────────────────────────────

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
