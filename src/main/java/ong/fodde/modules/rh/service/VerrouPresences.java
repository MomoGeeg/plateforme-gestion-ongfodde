package ong.fodde.modules.rh.service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import ong.fodde.shared.exception.BusinessException;

/**
 * Clôture mensuelle des présences : une fois un mois clôturé (table clotures_presence), aucun
 * pointage ni aucune justification (congé, mission) qui touche ce mois ne peut être créé ou modifié.
 */
@Component
public class VerrouPresences {

    @PersistenceContext
    private EntityManager em;

    @Transactional(readOnly = true)
    public boolean estClos(YearMonth mois) {
        return !em.createNativeQuery("select 1 from clotures_presence where mois = :m")
                .setParameter("m", mois.toString()).getResultList().isEmpty();
    }

    /** Refuse l'opération si un mois de la période [du, au] est clôturé. */
    @Transactional(readOnly = true)
    public void verifierOuvert(LocalDate du, LocalDate au, String operation) {
        if (du == null) {
            return;
        }
        LocalDate fin = au == null || au.isBefore(du) ? du : au;
        @SuppressWarnings("unchecked")
        List<Object> clos = em.createNativeQuery(
                "select mois from clotures_presence where mois between :a and :b order by mois")
                .setParameter("a", YearMonth.from(du).toString())
                .setParameter("b", YearMonth.from(fin).toString())
                .getResultList();
        if (!clos.isEmpty()) {
            YearMonth m = YearMonth.parse(clos.get(0).toString().trim());
            throw new BusinessException("Le mois " + libelle(m) + " est clôturé pour les présences : "
                    + operation + " impossible.");
        }
    }

    /** Libellé d'un mois : « novembre 2026 ». */
    public static String libelle(YearMonth m) {
        return m.getMonth().getDisplayName(TextStyle.FULL, Locale.FRENCH) + " " + m.getYear();
    }
}
