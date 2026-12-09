package ong.fodde.modules.rh.service;

import java.sql.Date;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/** Jours ouvrés des congés : sans samedis, dimanches ni jours fériés (table jours_feries). */
@Component
public class CalendrierConges {

    @PersistenceContext
    private EntityManager em;

    /** Jours fériés compris entre deux dates, bornes incluses. */
    @Transactional(readOnly = true)
    public Set<LocalDate> feries(LocalDate du, LocalDate au) {
        @SuppressWarnings("unchecked")
        List<Object> lignes = em.createNativeQuery("select jour from jours_feries where jour between :du and :au")
                .setParameter("du", du).setParameter("au", au).getResultList();
        Set<LocalDate> jours = new HashSet<>();
        for (Object o : lignes) {
            jours.add(o instanceof Date d ? d.toLocalDate() : (LocalDate) o);
        }
        return jours;
    }

    @Transactional(readOnly = true)
    public int joursOuvres(LocalDate debut, LocalDate fin) {
        return compter(debut, fin, feries(debut, fin));
    }

    /** Jours ouvrés entre deux dates incluses, les jours fériés étant connus. */
    public static int compter(LocalDate debut, LocalDate fin, Set<LocalDate> feries) {
        int n = 0;
        for (LocalDate j = debut; !j.isAfter(fin); j = j.plusDays(1)) {
            if (ouvre(j, feries)) {
                n++;
            }
        }
        return n;
    }

    public static boolean weekEnd(LocalDate j) {
        return j.getDayOfWeek() == DayOfWeek.SATURDAY || j.getDayOfWeek() == DayOfWeek.SUNDAY;
    }

    public static boolean ouvre(LocalDate j, Set<LocalDate> feries) {
        return !weekEnd(j) && !feries.contains(j);
    }
}
