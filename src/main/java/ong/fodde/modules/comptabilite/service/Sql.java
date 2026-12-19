package ong.fodde.modules.comptabilite.service;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

/** Conversions des colonnes lues en SQL natif (Hibernate peut rendre java.sql.* ou java.time.*). */
final class Sql {

    private Sql() {
    }

    static UUID uuid(Object o) {
        return o == null ? null : o instanceof UUID u ? u : UUID.fromString(o.toString());
    }

    static BigDecimal dec(Object o) {
        return o == null ? null : o instanceof BigDecimal b ? b : new BigDecimal(o.toString());
    }

    static BigDecimal decOuZero(Object o) {
        BigDecimal d = dec(o);
        return d == null ? BigDecimal.ZERO : d;
    }

    static String str(Object o) {
        return o == null ? null : o.toString();
    }

    static int entier(Object o) {
        return o == null ? 0 : ((Number) o).intValue();
    }

    static long lng(Object o) {
        return o == null ? 0 : ((Number) o).longValue();
    }

    static boolean bool(Object o) {
        return o != null && (o instanceof Boolean b ? b : Boolean.parseBoolean(o.toString()));
    }

    static LocalDate jour(Object o) {
        if (o == null) {
            return null;
        }
        if (o instanceof LocalDate d) {
            return d;
        }
        if (o instanceof java.sql.Date d) {
            return d.toLocalDate();
        }
        if (o instanceof Timestamp t) {
            return t.toLocalDateTime().toLocalDate();
        }
        if (o instanceof LocalDateTime t) {
            return t.toLocalDate();
        }
        return LocalDate.parse(o.toString().substring(0, 10));
    }

    static LocalDateTime instant(Object o) {
        if (o == null) {
            return null;
        }
        if (o instanceof LocalDateTime t) {
            return t;
        }
        if (o instanceof Timestamp t) {
            return t.toLocalDateTime();
        }
        LocalDate d = jour(o);
        return d == null ? null : d.atStartOfDay();
    }

    /** « Prénom NOM » à partir de prénom et nom (null si les deux sont vides). */
    static String personne(Object prenom, Object nom) {
        String p = prenom == null ? "" : prenom.toString().trim();
        String n = nom == null ? "" : nom.toString().trim();
        String s = (p + " " + n).trim();
        return s.isEmpty() ? null : s;
    }

    /** Expression SQL « prénom nom » d'un alias users. */
    static String nomUser(String alias) {
        return "trim(coalesce(" + alias + ".prenom, '') || ' ' || coalesce(" + alias + ".nom, ''))";
    }
}
