package ong.fodde.modules.rh.service;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.sql.Timestamp;
import java.util.UUID;

/** Conversions des colonnes lues par requêtes natives (pages RH de la RAF). */
final class RhSql {

    private RhSql() {
    }

    static UUID uuid(Object o) {
        return o == null ? null : o instanceof UUID u ? u : UUID.fromString(o.toString());
    }

    static BigDecimal dec(Object o) {
        return o == null ? null : o instanceof BigDecimal b ? b : new BigDecimal(o.toString());
    }

    static int entier(Object o) {
        return o == null ? 0 : ((Number) o).intValue();
    }

    static String texte(Object o) {
        return o == null ? null : o.toString();
    }

    static LocalDate jour(Object o) {
        if (o == null) {
            return null;
        }
        return o instanceof LocalDate d ? d : ((Date) o).toLocalDate();
    }

    static LocalDateTime instant(Object o) {
        if (o == null) {
            return null;
        }
        return o instanceof LocalDateTime d ? d : ((Timestamp) o).toLocalDateTime();
    }
}
