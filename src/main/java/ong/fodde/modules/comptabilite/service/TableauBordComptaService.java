package ong.fodde.modules.comptabilite.service;

import static ong.fodde.modules.comptabilite.service.Sql.dec;
import static ong.fodde.modules.comptabilite.service.Sql.jour;
import static ong.fodde.modules.comptabilite.service.Sql.lng;
import static ong.fodde.modules.comptabilite.service.Sql.str;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ong.fodde.modules.comptabilite.dto.ComptaDtos.Alerte;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.BonResume;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.Compte;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.Compteurs;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.Decaissement;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.DemandeIntegrable;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.ProjetDecaisse;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.TableauBord;
import jakarta.persistence.EntityManager;

/** Tableau de bord du comptable : indicateurs, à traiter, alertes, décaissements du mois, soldes. */
@Service
@Transactional(readOnly = true)
public class TableauBordComptaService {

    private static final int LIGNES = 8;

    private final EntityManager em;
    private final ComptesService comptes;
    private final AppelFondsService appels;
    private final DecaissementService decaissements;
    private final AchatService achats;

    public TableauBordComptaService(EntityManager em, ComptesService comptes, AppelFondsService appels,
                                    DecaissementService decaissements, AchatService achats) {
        this.em = em;
        this.comptes = comptes;
        this.appels = appels;
        this.decaissements = decaissements;
        this.achats = achats;
    }

    public Compteurs compteurs(LocalDate aujourdhui) {
        return new Compteurs(appels.demandesIntegrables(aujourdhui).size(), decaissements.aPayer(aujourdhui).size());
    }

    @SuppressWarnings("unchecked")
    public TableauBord tableau(LocalDate aujourdhui) {
        int delaiAlerte = comptes.parametreEntier("delai_alerte_demande_jours", 3);
        List<DemandeIntegrable> aPreparer = appels.demandesIntegrables(aujourdhui);
        long anciens = aPreparer.stream().filter(d -> d.joursAttente() > delaiAlerte).count();
        List<Decaissement> aPayer = decaissements.aPayer(aujourdhui);
        BigDecimal montantAPayer = aPayer.stream().map(Decaissement::montant).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<BonResume> bons = achats.bons(aujourdhui);
        List<BonResume> enCours = bons.stream().filter(b -> "EMIS".equals(b.statut()) || "LIVRE".equals(b.statut())).toList();
        List<BonResume> retards = bons.stream().filter(BonResume::enRetard).toList();
        long nonRapproches = lng(em.createNativeQuery("select count(*) from mouvements_tresorerie where is_deleted = false "
                + "and coalesce(statut_rapprochement, 'NON_RAPPROCHE') <> 'RAPPROCHE'").getSingleResult());
        LocalDate dernierRapprochement = jour(em.createNativeQuery(
                "select max(date_releve) from releves_tresorerie where rapproche").getSingleResult());
        List<Compte> soldes = comptes.comptes();

        List<Alerte> alertes = new ArrayList<>();
        // Pièces : justifications en retard.
        List<Object[]> retardsPieces = em.createNativeQuery("select l.beneficiaire, a.numero, d.date_limite_justification "
                + "from decaissements_af d join lignes_appel_fonds l on l.id = d.ligne_appel_fonds_id join appels_fonds a on a.id = l.appel_fonds_id "
                + "where d.statut = 'PAYE' and d.date_limite_justification < :j order by d.date_limite_justification")
                .setParameter("j", aujourdhui).getResultList();
        retardsPieces.forEach(r -> alertes.add(new Alerte("PIECE", "Justificatif en retard · " + nonVide(str(r[0])),
                str(r[1]) + " · échéance " + date(jour(r[2])))));
        // Circuit : appels en validation depuis plus de N jours.
        List<Object[]> lents = em.createNativeQuery("select a.numero, a.statut, cast(a.soumis_le as date) from appels_fonds a "
                + "where a.is_deleted = false and a.statut in ('VALIDATION_RAF', 'VALIDATION_RP') and a.soumis_le < :lim order by a.soumis_le")
                .setParameter("lim", aujourdhui.minusDays(delaiAlerte).atStartOfDay()).getResultList();
        lents.forEach(r -> alertes.add(new Alerte("CIRCUIT", str(r[0]) + " en attente de "
                + ("VALIDATION_RAF".equals(str(r[1])) ? "la RAF" : "le RP"), "Soumis le " + date(jour(r[2])))));
        // Banque : écarts de rapprochement.
        soldes.stream().filter(c -> c.ecart() != null).forEach(c -> alertes.add(new Alerte("BANQUE",
                "Écart de rapprochement · " + c.nom(), montant(c.ecart()) + " à expliquer")));
        // Achats : livraisons en retard.
        retards.forEach(b -> alertes.add(new Alerte("ACHAT", "Livraison en retard · " + b.numero(),
                b.fournisseur() + " · prévue le " + date(b.livraisonPrevue()))));
        // Budget : lignes sous le seuil.
        int seuil = comptes.parametreEntier("seuil_solde_budget_pct", 20);
        List<Object[]> lignes = em.createNativeQuery("select coalesce(p.nom_court, p.titre), lb.code, lb.intitule, lb.montant, "
                + "lb.montant - coalesce((select sum(l.montant) from lignes_appel_fonds l join appels_fonds a on a.id = l.appel_fonds_id "
                + "where l.ligne_budget_id = lb.id and l.is_deleted = false and a.is_deleted = false and a.statut not in ('REJETE', 'ANNULE')), 0) "
                + "from lignes_budget_projet lb join projets p on p.id = lb.projet_id where lb.montant > 0 "
                + "and exists (select 1 from lignes_appel_fonds l where l.ligne_budget_id = lb.id and l.is_deleted = false) "
                + "order by 5 / lb.montant").getResultList();
        lignes.stream().filter(r -> Montants.soldeFaible(dec(r[4]), dec(r[3]), seuil)).limit(3).forEach(r -> alertes.add(new Alerte("BUDGET",
                "Ligne " + nonVide(str(r[1])) + " · " + str(r[0]), "Reste " + montant(dec(r[4])) + " sur " + montant(dec(r[3])))));

        // Décaissements du mois par projet.
        YearMonth mois = YearMonth.from(aujourdhui);
        List<Object[]> parProjet = em.createNativeQuery("select coalesce(p.nom_court, p.titre, 'Sans projet'), "
                + "coalesce(f.libelle_court, b.sigle, b.nom), sum(m.sortie) from mouvements_tresorerie m "
                + "left join lignes_budget_projet lb on lb.id = m.ligne_budget_id left join financements f on f.id = lb.financement_id "
                + "left join bailleurs b on b.id = f.bailleur_id left join projets p on p.id = coalesce(m.projet_id, lb.projet_id) "
                + "where m.is_deleted = false and m.origine = 'APPEL_FONDS' and m.sortie is not null "
                + "and m.date_mouvement between :d and :f group by 1, 2 order by 3 desc")
                .setParameter("d", mois.atDay(1)).setParameter("f", mois.atEndOfMonth()).getResultList();

        return new TableauBord(aPreparer.size(), anciens, aPayer.size(), montantAPayer, enCours.size(), retards.size(),
                nonRapproches, dernierRapprochement, aPreparer.stream().limit(LIGNES).toList(), aPayer.stream().limit(LIGNES).toList(),
                alertes, mois.getMonth().getDisplayName(TextStyle.FULL, Locale.FRENCH),
                parProjet.stream().map(r -> new ProjetDecaisse(str(r[0]), str(r[1]), dec(r[2]))).toList(), soldes);
    }

    private static String nonVide(String s) {
        return s == null || s.isBlank() ? "-" : s;
    }

    private static String date(LocalDate d) {
        return d == null ? "-" : String.format("%02d/%02d", d.getDayOfMonth(), d.getMonthValue());
    }

    /** « 45 000 F ». */
    static String montant(BigDecimal m) {
        if (m == null) {
            return "-";
        }
        NumberFormat f = NumberFormat.getIntegerInstance(Locale.FRANCE);
        return f.format(m).replace(' ', ' ').replace(' ', ' ') + " F";
    }
}
