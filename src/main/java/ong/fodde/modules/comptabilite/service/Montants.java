package ong.fodde.modules.comptabilite.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

/**
 * Règles de calcul de l'espace Comptabilité, sans base de données (testées à part) :
 * montant en lettres, exercice et numéro d'un appel de fonds, échéance de justification.
 */
public final class Montants {

    private Montants() {
    }

    private static final String[] UNITES = {"zéro", "un", "deux", "trois", "quatre", "cinq", "six", "sept", "huit",
        "neuf", "dix", "onze", "douze", "treize", "quatorze", "quinze", "seize", "dix-sept", "dix-huit", "dix-neuf"};
    private static final String[] DIZAINES = {"", "", "vingt", "trente", "quarante", "cinquante", "soixante",
        "soixante", "quatre-vingt", "quatre-vingt"};

    /** « un million deux cent quatre-vingt mille francs CFA » (montant arrondi au franc). */
    public static String enLettres(BigDecimal montant) {
        if (montant == null) {
            return null;
        }
        long n = montant.setScale(0, RoundingMode.HALF_UP).longValueExact();
        return (n < 0 ? "moins " : "") + nombre(Math.abs(n)) + " francs CFA";
    }

    /** Nombre en toutes lettres (orthographe traditionnelle). */
    static String nombre(long n) {
        if (n == 0) {
            return "zéro";
        }
        StringBuilder s = new StringBuilder();
        long milliards = n / 1_000_000_000L;
        long millions = (n / 1_000_000L) % 1000;
        long milliers = (n / 1000L) % 1000;
        int reste = (int) (n % 1000);
        if (milliards > 0) {
            s.append(nombre(milliards)).append(milliards > 1 ? " milliards" : " milliard");
        }
        if (millions > 0) {
            espace(s).append(centaines((int) millions, false)).append(millions > 1 ? " millions" : " million");
        }
        if (milliers > 0) {
            espace(s).append(milliers == 1 ? "mille" : centaines((int) milliers, true) + " mille");
        }
        if (reste > 0) {
            espace(s).append(centaines(reste, false));
        }
        return s.toString();
    }

    private static StringBuilder espace(StringBuilder s) {
        return s.isEmpty() ? s : s.append(' ');
    }

    /** 1 à 999 ; devantMille : « deux cent mille » (cent invariable devant mille). */
    private static String centaines(int n, boolean devantMille) {
        int c = n / 100;
        int r = n % 100;
        StringBuilder s = new StringBuilder();
        if (c > 0) {
            if (c > 1) {
                s.append(UNITES[c]).append(' ');
            }
            s.append("cent");
            if (c > 1 && r == 0 && !devantMille) {
                s.append('s');
            }
        }
        if (r > 0) {
            espace(s).append(dizaines(r, devantMille));
        }
        return s.toString();
    }

    private static String dizaines(int n, boolean devantMille) {
        if (n < 20) {
            return UNITES[n];
        }
        int d = n / 10;
        int u = n % 10;
        if (d == 7 || d == 9) {
            u += 10;
        }
        String base = DIZAINES[d];
        if (u == 0) {
            return d == 8 && !devantMille ? base + "s" : base;
        }
        if ((u == 1 || u == 11) && d != 8 && d != 9) {
            return base + " et " + UNITES[u];
        }
        return base + "-" + UNITES[u];
    }

    /**
     * Exercice d'une date selon le format du compte : ANNEE → « 2026 » ; FY → « FY27 » pour un exercice
     * qui commence le mois indiqué (juillet 2026 à juin 2027 = FY27).
     */
    public static String exercice(LocalDate date, String format, int moisDebut) {
        if ("FY".equals(format)) {
            int fin = moisDebut <= 1 ? date.getYear()
                    : date.getMonthValue() >= moisDebut ? date.getYear() + 1 : date.getYear();
            return "FY" + String.format("%02d", fin % 100);
        }
        return String.valueOf(date.getYear());
    }

    /** « ChildFund N°007-FY27 ». */
    public static String numeroAppel(String prefixe, int ordre, String exercice) {
        return prefixe + " N°" + String.format("%03d", ordre) + "-" + exercice;
    }

    /** Échéance d'une justification : RETARD si dépassée, PROCHE si dans les 3 jours, sinon OK. */
    public static String echeance(LocalDate limite, LocalDate aujourdhui) {
        if (limite == null) {
            return "OK";
        }
        if (limite.isBefore(aujourdhui)) {
            return "RETARD";
        }
        return limite.minusDays(3).isAfter(aujourdhui) ? "OK" : "PROCHE";
    }

    /** Vrai si le solde après appel est sous le seuil (en %) du montant de la ligne budgétaire. */
    public static boolean soldeFaible(BigDecimal soldeApres, BigDecimal montantLigne, int seuilPct) {
        if (soldeApres == null || montantLigne == null || montantLigne.signum() <= 0) {
            return false;
        }
        return soldeApres.multiply(BigDecimal.valueOf(100))
                .compareTo(montantLigne.multiply(BigDecimal.valueOf(seuilPct))) < 0;
    }
}
