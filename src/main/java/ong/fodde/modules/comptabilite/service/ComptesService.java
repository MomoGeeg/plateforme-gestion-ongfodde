package ong.fodde.modules.comptabilite.service;

import static ong.fodde.modules.comptabilite.service.Sql.dec;
import static ong.fodde.modules.comptabilite.service.Sql.decOuZero;
import static ong.fodde.modules.comptabilite.service.Sql.entier;
import static ong.fodde.modules.comptabilite.service.Sql.jour;
import static ong.fodde.modules.comptabilite.service.Sql.str;
import static ong.fodde.modules.comptabilite.service.Sql.uuid;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.Compte;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.LigneBudget;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.ProjetBudget;
import ong.fodde.shared.exception.BusinessException;

/**
 * Comptes de trésorerie et paramètres financiers lus par l'espace Comptabilité. Le solde affiché est celui
 * du dernier relevé, comme sur les pages Trésorerie de la RAF (mêmes chiffres partout).
 */
@Service
@Transactional(readOnly = true)
public class ComptesService {

    /** Libellé d'imputation d'une ligne budgétaire (alias lb, f, b) : « ChildFund FY27 · Parrainage · 4.13 ». */
    static final String IMPUTATION = "nullif(concat_ws(' · ', coalesce(f.libelle_court, b.sigle, b.nom), lb.rubrique, lb.code), '')";

    /** Jointures de l'imputation à partir d'une colonne ligne_budget_id. */
    static String joinImputation(String colonneLigne) {
        return " left join lignes_budget_projet lb on lb.id = " + colonneLigne
                + " left join financements f on f.id = lb.financement_id left join bailleurs b on b.id = f.bailleur_id ";
    }

    /**
     * Compte qui paie une ligne budgétaire (alias f) : le compte du bailleur de la convention, sinon le
     * premier compte bancaire sans bailleur (compte principal).
     */
    static final String COMPTE_DE_LIGNE = "coalesce((select c.id from comptes_tresorerie c where c.actif and f.bailleur_id is not null "
            + "and c.bailleur_id = f.bailleur_id order by c.ordre_affichage limit 1), "
            + "(select c.id from comptes_tresorerie c where c.actif and c.bailleur_id is null and c.type <> 'CAISSE' "
            + "order by c.ordre_affichage limit 1))";

    private final EntityManager em;

    public ComptesService(EntityManager em) {
        this.em = em;
    }

    @SuppressWarnings("unchecked")
    public List<Compte> comptes() {
        List<Object[]> lignes = em.createNativeQuery(
                "select c.id, c.nom_court, c.type, c.banque, c.ordre_affichage, r.solde, c.plafond, c.code_journal_sage, "
                + "(select max(rt.date_releve) from releves_tresorerie rt where rt.compte_id = c.id and rt.rapproche), "
                + "(select rt.solde - rt.solde_comptable from releves_tresorerie rt where rt.compte_id = c.id "
                + "  and not rt.rapproche and rt.solde_comptable is not null order by rt.date_releve desc, rt.created_at desc limit 1), "
                + "coalesce((select sum(coalesce(m.entree, 0) - coalesce(m.sortie, 0)) from mouvements_tresorerie m "
                + "  where m.compte_id = c.id and m.is_deleted = false and (r.date_releve is null or m.date_mouvement > r.date_releve)), 0), "
                + "c.bailleur_id "
                + "from comptes_tresorerie c left join lateral (select rt.solde, rt.date_releve from releves_tresorerie rt "
                + "where rt.compte_id = c.id order by rt.date_releve desc, rt.created_at desc limit 1) r on true "
                + "where c.actif = true order by c.ordre_affichage, c.nom_court").getResultList();
        return lignes.stream().map(r -> {
            BigDecimal solde = dec(r[5]);
            BigDecimal ecart = dec(r[9]);
            if (ecart != null && ecart.signum() == 0) {
                ecart = null;
            }
            String type = "CAISSE".equals(r[2]) ? "CAISSE" : r[11] == null ? "COURANT" : "PROJET";
            BigDecimal disponible = solde == null ? decOuZero(r[10]) : solde.add(decOuZero(r[10]));
            return new Compte(uuid(r[0]), str(r[1]), type, str(r[3]), entier(r[4]), solde, disponible, dec(r[6]),
                    str(r[7]), jour(r[8]), ecart == null ? null : ecart.abs());
        }).toList();
    }

    public Compte compte(UUID id) {
        return comptes().stream().filter(c -> c.id().equals(id)).findFirst()
                .orElseThrow(() -> new BusinessException("Compte de trésorerie introuvable"));
    }

    /** Projets qui ont des lignes budgétaires, avec leurs lignes : « ChildFund FY27 · Parrainage · 4.13 Transport ». */
    @SuppressWarnings("unchecked")
    public List<ProjetBudget> projets() {
        List<Object[]> r = em.createNativeQuery("select p.id, coalesce(p.nom_court, p.titre), lb.id, concat_ws(' ', " + IMPUTATION
                + ", lb.intitule) from lignes_budget_projet lb join projets p on p.id = lb.projet_id "
                + "left join financements f on f.id = lb.financement_id left join bailleurs b on b.id = f.bailleur_id "
                + "where p.is_deleted = false order by 2, lb.code").getResultList();
        Map<UUID, ProjetBudget> projets = new LinkedHashMap<>();
        r.forEach(x -> projets.computeIfAbsent(uuid(x[0]), k -> new ProjetBudget(k, str(x[1]), new ArrayList<>()))
                .lignes().add(new LigneBudget(uuid(x[2]), str(x[3]))));
        return List.copyOf(projets.values());
    }

    /** Pas de mouvement daté dans une période déjà rapprochée. */
    public void verifierNonRapproche(UUID compte, LocalDate date) {
        Object dernier = em.createNativeQuery("select max(date_releve) from releves_tresorerie where compte_id = :c and rapproche")
                .setParameter("c", compte).getSingleResult();
        LocalDate d = jour(dernier);
        if (d != null && !date.isAfter(d)) {
            throw new BusinessException("Cette date tombe dans une période déjà rapprochée (jusqu'au "
                    + String.format("%02d/%02d/%d", d.getDayOfMonth(), d.getMonthValue(), d.getYear()) + ")");
        }
    }

    /** Un mouvement ajouté après coup change le solde comptable des relevés non rapprochés qui le suivent. */
    public void reporterSurReleves(UUID compte, LocalDate date, BigDecimal montant) {
        em.createNativeQuery("update releves_tresorerie set solde_comptable = solde_comptable + :m where compte_id = :c "
                + "and not rapproche and solde_comptable is not null and date_releve >= :d")
                .setParameter("m", montant).setParameter("c", compte).setParameter("d", date).executeUpdate();
    }

    /** Valeur d'un paramètre financier, ou la valeur par défaut s'il manque ou est vide. */
    public String parametre(String cle, String defaut) {
        List<?> r = em.createNativeQuery("select valeur from parametres_financiers where cle = :cle")
                .setParameter("cle", cle).getResultList();
        String v = r.isEmpty() || r.get(0) == null ? null : r.get(0).toString().trim();
        return v == null || v.isEmpty() ? defaut : v;
    }

    public int parametreEntier(String cle, int defaut) {
        try {
            return Integer.parseInt(parametre(cle, String.valueOf(defaut)));
        } catch (NumberFormatException e) {
            return defaut;
        }
    }
}
