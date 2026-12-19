package ong.fodde.modules.comptabilite.service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.List;

import ong.fodde.modules.comptabilite.dto.ComptaDtos.OperationSage;

/**
 * Fichier d'export vers Sage, isolé ici : le format d'import exact de Sage reste à confirmer avec le
 * cabinet (19/12/2026). En attendant, CSV générique « ; », UTF-8 avec BOM (lisible dans Excel), une ligne
 * par opération : date, journal, pièce, libellé, compte, analytique, débit, crédit. Une sortie de trésorerie
 * est portée au débit du compte de charge, une entrée au crédit du compte de tiers.
 */
public final class SageCsv {

    private SageCsv() {
    }

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    static final String ENTETE = "date;journal;piece;libelle;compte;analytique;debit;credit";

    public static byte[] generer(List<OperationSage> operations) {
        StringBuilder s = new StringBuilder("﻿").append(ENTETE).append("\r\n");
        for (OperationSage o : operations) {
            s.append(o.date() == null ? "" : DATE.format(o.date())).append(';')
                    .append(champ(o.journal())).append(';')
                    .append(champ(o.piece())).append(';')
                    .append(champ(o.libelle())).append(';')
                    .append(champ(o.compteSage())).append(';')
                    .append(champ(o.analytique())).append(';')
                    .append(montant(o.debit())).append(';')
                    .append(montant(o.credit())).append("\r\n");
        }
        return s.toString().getBytes(StandardCharsets.UTF_8);
    }

    static String champ(String v) {
        if (v == null) {
            return "";
        }
        String t = v.replace('\r', ' ').replace('\n', ' ');
        return t.contains(";") || t.contains("\"") ? "\"" + t.replace("\"", "\"\"") + "\"" : t;
    }

    static String montant(BigDecimal m) {
        return m == null || m.signum() == 0 ? "" : m.stripTrailingZeros().toPlainString().replace('.', ',');
    }
}
