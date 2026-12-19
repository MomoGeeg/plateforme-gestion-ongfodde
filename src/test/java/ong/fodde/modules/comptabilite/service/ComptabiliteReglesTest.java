package ong.fodde.modules.comptabilite.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import ong.fodde.modules.comptabilite.dto.ComptaDtos.Compte;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.OperationSage;
import ong.fodde.shared.exception.BusinessException;

/** Règles de l'espace Comptabilité testables sans base : montants, numéros, échéances, virements, CSV Sage. */
class ComptabiliteReglesTest {

    @Test
    void montantEnLettres() {
        assertEquals("un million deux cent quatre-vingt mille francs CFA", Montants.enLettres(new BigDecimal("1280000")));
        assertEquals("six cent quatre-vingt-sept mille francs CFA", Montants.enLettres(new BigDecimal("687000")));
        assertEquals("deux cents francs CFA", Montants.enLettres(new BigDecimal("200")));
        assertEquals("deux cent mille francs CFA", Montants.enLettres(new BigDecimal("200000")));
        assertEquals("quatre-vingts francs CFA", Montants.enLettres(new BigDecimal("80")));
        assertEquals("soixante et onze francs CFA", Montants.enLettres(new BigDecimal("71")));
        assertEquals("quatre-vingt-onze francs CFA", Montants.enLettres(new BigDecimal("91")));
        assertEquals("vingt et un mille francs CFA", Montants.enLettres(new BigDecimal("21000")));
        assertEquals("mille cinq cents francs CFA", Montants.enLettres(new BigDecimal("1500")));
        assertEquals("deux millions deux cent quarante mille francs CFA", Montants.enLettres(new BigDecimal("2240000")));
        assertEquals("zéro francs CFA", Montants.enLettres(BigDecimal.ZERO));
    }

    @Test
    void exerciceEtNumero() {
        assertEquals("2026", Montants.exercice(LocalDate.of(2026, 12, 19), "ANNEE", 1));
        assertEquals("FY27", Montants.exercice(LocalDate.of(2026, 12, 19), "FY", 7));
        assertEquals("FY27", Montants.exercice(LocalDate.of(2026, 7, 1), "FY", 7));
        assertEquals("FY26", Montants.exercice(LocalDate.of(2026, 6, 30), "FY", 7));
        assertEquals("ChildFund N°007-FY27", Montants.numeroAppel("ChildFund", 7, "FY27"));
        assertEquals("Principal N°031-2026", Montants.numeroAppel("Principal", 31, "2026"));
    }

    @Test
    void echeanceDeJustification() {
        LocalDate j = LocalDate.of(2026, 12, 19);
        assertEquals("RETARD", Montants.echeance(LocalDate.of(2026, 12, 18), j));
        assertEquals("PROCHE", Montants.echeance(LocalDate.of(2026, 12, 19), j));
        assertEquals("PROCHE", Montants.echeance(LocalDate.of(2026, 12, 22), j));
        assertEquals("OK", Montants.echeance(LocalDate.of(2026, 12, 23), j));
    }

    @Test
    void soldeBudgetaireFaibleSousVingtPourCent() {
        assertTrue(Montants.soldeFaible(new BigDecimal("190000"), new BigDecimal("1000000"), 20));
        assertFalse(Montants.soldeFaible(new BigDecimal("200000"), new BigDecimal("1000000"), 20));
        assertFalse(Montants.soldeFaible(null, new BigDecimal("1000000"), 20));
    }

    private static Compte compte(String nom, String type, String disponible, String plafond) {
        return new Compte(UUID.randomUUID(), nom, type, null, 1, new BigDecimal(disponible), new BigDecimal(disponible),
                plafond == null ? null : new BigDecimal(plafond), null, null, null);
    }

    @Test
    void virementControleSoldeEtPlafondDeCaisse() {
        Compte principal = compte("Principal", "COURANT", "1000000", null);
        Compte caisse = compte("Caisse", "CAISSE", "700000", "1000000");
        assertDoesNotThrow(() -> TresorerieComptaService.verifierVirement(principal, caisse, new BigDecimal("300000")));
        BusinessException plafond = assertThrows(BusinessException.class,
                () -> TresorerieComptaService.verifierVirement(principal, caisse, new BigDecimal("300001")));
        assertTrue(plafond.getMessage().contains("plafond"));
        BusinessException solde = assertThrows(BusinessException.class,
                () -> TresorerieComptaService.verifierVirement(caisse, principal, new BigDecimal("800000")));
        assertTrue(solde.getMessage().contains("Solde insuffisant"));
    }

    @Test
    void livraisonEnRetard() {
        LocalDate j = LocalDate.of(2026, 12, 19);
        assertTrue(AchatService.enRetard("EMIS", LocalDate.of(2026, 12, 5), j));
        assertFalse(AchatService.enRetard("LIVRE", LocalDate.of(2026, 12, 5), j));
        assertFalse(AchatService.enRetard("EMIS", LocalDate.of(2026, 12, 23), j));
    }

    @Test
    void moisInvalideRefuse() {
        assertEquals("2026-11", TresorerieComptaService.mois("2026-11").toString());
        assertThrows(BusinessException.class, () -> TresorerieComptaService.mois("novembre"));
        assertThrows(BusinessException.class, () -> TresorerieComptaService.mois(null));
    }

    @Test
    void csvSageGenerique() {
        OperationSage paiement = new OperationSage(UUID.randomUUID(), LocalDate.of(2026, 12, 7), "BQ2", "DCH-2026-0398",
                "Visite; points de collecte", "6248", "AECID", new BigDecimal("180000.00"), null, false, "PRETE", null);
        OperationSage tranche = new OperationSage(UUID.randomUUID(), LocalDate.of(2026, 11, 3), "BQ3", null,
                "Tranche ChildFund", "4581", "AC", null, new BigDecimal("18000000"), true, "PRETE", null);
        String csv = new String(SageCsv.generer(List.of(paiement, tranche)), StandardCharsets.UTF_8);
        String[] lignes = csv.substring(1).split("\r\n");
        assertEquals(SageCsv.ENTETE, lignes[0]);
        assertEquals("07/12/2026;BQ2;DCH-2026-0398;\"Visite; points de collecte\";6248;AECID;180000;", lignes[1]);
        assertEquals("03/11/2026;BQ3;;Tranche ChildFund;4581;AC;;18000000", lignes[2]);
    }

    @Test
    void montantAffiche() {
        assertEquals("45 000 F", TableauBordComptaService.montant(new BigDecimal("45000")));
    }

    @Test
    void partConsommeeArrondie() {
        assertEquals(92, TableauBordComptaService.consomme(new BigDecimal("120000"), new BigDecimal("1500000")));
        assertEquals(0, TableauBordComptaService.consomme(new BigDecimal("500"), new BigDecimal("500")));
    }
}
