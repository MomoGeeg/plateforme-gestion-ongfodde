package ong.fodde.modules.rh.service;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.sql.Timestamp;
import java.util.UUID;

/** Conversions des colonnes lues par requêtes natives (pages RH de la RAF). */
public final class RhSql {

    private RhSql() {
    }

    public static UUID uuid(Object o) {
        return o == null ? null : o instanceof UUID u ? u : UUID.fromString(o.toString());
    }

    public static BigDecimal dec(Object o) {
        return o == null ? null : o instanceof BigDecimal b ? b : new BigDecimal(o.toString());
    }

    public static int entier(Object o) {
        return o == null ? 0 : ((Number) o).intValue();
    }

    public static String texte(Object o) {
        return o == null ? null : o.toString();
    }

    public static LocalDate jour(Object o) {
        if (o == null) {
            return null;
        }
        return o instanceof LocalDate d ? d : ((Date) o).toLocalDate();
    }

    public static LocalDateTime instant(Object o) {
        if (o == null) {
            return null;
        }
        return o instanceof LocalDateTime d ? d : ((Timestamp) o).toLocalDateTime();
    }
}
