package ong.fodde.modules.comptabilite.service;

import static ong.fodde.modules.comptabilite.service.Sql.bool;
import static ong.fodde.modules.comptabilite.service.Sql.dec;
import static ong.fodde.modules.comptabilite.service.Sql.jour;
import static ong.fodde.modules.comptabilite.service.Sql.str;
import static ong.fodde.modules.comptabilite.service.Sql.uuid;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.CodeSage;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.ExportSage;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.LigneSage;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.OperationSage;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.ParametreSageRequest;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.ParametresSage;
import ong.fodde.shared.exception.BusinessException;

/**
 * Export Sage du mois : les mouvements de trésorerie avec leur compte Sage et leur code analytique.
 * Règles : sans compte Sage, non exportable (à compléter) ; sans justificatif, exportable mais signalé ;
 * déjà exporté, exclu. Le fichier est produit par SageCsv (format à confirmer).
 */
@Service
@Transactional
public class SageService {

    private final EntityManager em;
    private final ComptesService comptes;
    private final Pieces pieces;

    public SageService(EntityManager em, ComptesService comptes, Pieces pieces) {
        this.em = em;
        this.comptes = comptes;
        this.pieces = pieces;
    }

    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public ExportSage operations(String moisTexte) {
        YearMonth ym = TresorerieComptaService.mois(moisTexte);
        String tranches = comptes.parametre("sage_compte_tranches", "");
        String virements = comptes.parametre("sage_compte_virements", "");
        List<Object[]> rows = em.createNativeQuery(
                "select m.id, m.date_mouvement, c.code_journal_sage, "
                + "coalesce(bc.numero, 'AF ' || a.numero || ' · L' || l.ordre, m.reference, a.numero), m.libelle, "
                + "case m.origine when 'TRANCHE' then nullif(cast(:tranches as varchar), '') when 'VIREMENT' then nullif(cast(:virements as varchar), '') "
                // Opérations sans ligne budgétaire : compte général de leur nature (page Paramètres).
                + "when 'CHARGES_SOCIALES' then coalesce(lb.compte_sage, nullif(cast(:charges as varchar), '')) "
                + "when 'FRAIS_BANCAIRES' then coalesce(lb.compte_sage, nullif(cast(:frais as varchar), '')) "
                + "when 'AUTRE' then coalesce(lb.compte_sage, nullif(cast(:autres as varchar), '')) else lb.compte_sage end, "
                + "nullif(concat_ws(' · ', p.code_analytique, nullif(concat_ws(' ', f.code_analytique, lb.code), '')), ''), m.sortie, m.entree, "
                + "m.piece_chemin is not null or d.statut = 'JUSTIFIE', cast(se.date_export as date), m.origine "
                + "from mouvements_tresorerie m join comptes_tresorerie c on c.id = m.compte_id "
                + "left join appels_fonds a on a.id = m.appel_fonds_id left join decaissements_af d on d.id = m.decaissement_af_id "
                + "left join lignes_appel_fonds l on l.id = d.ligne_appel_fonds_id "
                + "left join bons_commande bc on l.origine = 'FACTURE' and bc.id = l.origine_id "
                + "left join lignes_budget_projet lb on lb.id = m.ligne_budget_id left join financements f on f.id = lb.financement_id "
                + "left join projets p on p.id = coalesce(m.projet_id, lb.projet_id) left join sage_exports se on se.id = m.export_sage_id "
                + "where m.is_deleted = false and m.date_mouvement between :debut and :fin "
                + "order by m.date_mouvement, c.ordre_affichage, m.created_at")
                .setParameter("tranches", tranches).setParameter("virements", virements)
                .setParameter("charges", comptes.parametre("sage_compte_charges_sociales", ""))
                .setParameter("frais", comptes.parametre("sage_compte_frais_bancaires", ""))
                .setParameter("autres", comptes.parametre("sage_compte_autres", ""))
                .setParameter("debut", ym.atDay(1)).setParameter("fin", ym.atEndOfMonth()).getResultList();
        List<OperationSage> lignes = rows.stream().map(r -> {
            String compte = str(r[5]);
            String etat = r[10] != null ? "EXPORTEE" : compte == null || compte.isBlank() ? "COMPTE_MANQUANT" : "PRETE";
            return new OperationSage(uuid(r[0]), jour(r[1]), str(r[2]), str(r[3]), str(r[4]), compte == null || compte.isBlank() ? null : compte,
                    str(r[6]), dec(r[7]), dec(r[8]), bool(r[9]), etat, jour(r[10]));
        }).toList();
        long pretes = lignes.stream().filter(l -> "PRETE".equals(l.etat())).count();
        long sansJustif = lignes.stream().filter(l -> "PRETE".equals(l.etat()) && !l.justificatif()).count();
        long sansCompte = lignes.stream().filter(l -> "COMPTE_MANQUANT".equals(l.etat())).count();
        long virementsNb = rows.stream().filter(r -> "VIREMENT".equals(str(r[11]))).count();
        long sorties = rows.stream().filter(r -> !"VIREMENT".equals(str(r[11])) && r[7] != null).count();
        BigDecimal montantPret = lignes.stream().filter(l -> "PRETE".equals(l.etat()))
                .map(l -> l.debit() != null ? l.debit() : l.credit()).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new ExportSage(ym.toString(), lignes.size(), pretes, sansJustif, sansCompte, lignes, sorties,
                lignes.size() - sorties - virementsNb, virementsNb, montantPret);
    }

    /** Correspondances utilisées par l'export : comptes Sage, journaux et codes analytiques. */
    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public ParametresSage parametres() {
        List<Object[]> journaux = em.createNativeQuery("select id, nom_court, code_journal_sage from comptes_tresorerie "
                + "where actif order by ordre_affichage, nom_court").getResultList();
        List<Object[]> projets = em.createNativeQuery("select p.id, coalesce(p.nom_court, p.titre), p.code_analytique from projets p "
                + "where p.is_deleted = false and exists (select 1 from lignes_budget_projet lb where lb.projet_id = p.id) "
                + "order by 2").getResultList();
        List<Object[]> lignes = em.createNativeQuery("select lb.id, coalesce(p.nom_court, p.titre), " + ComptesService.IMPUTATION
                + ", lb.intitule, lb.compte_sage from lignes_budget_projet lb join projets p on p.id = lb.projet_id "
                + "left join financements f on f.id = lb.financement_id left join bailleurs b on b.id = f.bailleur_id "
                + "where p.is_deleted = false order by 2, lb.code").getResultList();
        return new ParametresSage(comptes.parametre("sage_compte_tranches", null), comptes.parametre("sage_compte_virements", null),
                comptes.parametre("sage_compte_charges_sociales", null), comptes.parametre("sage_compte_frais_bancaires", null),
                comptes.parametre("sage_compte_autres", null),
                journaux.stream().map(r -> new CodeSage(uuid(r[0]), str(r[1]), str(r[2]))).toList(),
                projets.stream().map(r -> new CodeSage(uuid(r[0]), str(r[1]), str(r[2]))).toList(),
                lignes.stream().map(r -> new LigneSage(uuid(r[0]), str(r[1]), str(r[2]), str(r[3]), str(r[4]))).toList());
    }

    /** Enregistre une correspondance ; valeur vide = correspondance retirée. */
    public void changerParametre(ParametreSageRequest req) {
        if (req == null || req.type() == null) {
            throw new BusinessException("Paramètre inconnu");
        }
        String v = req.valeur() == null ? "" : req.valeur().trim();
        if (!v.matches("[A-Za-z0-9 ._-]{0,20}") || "JOURNAL".equals(req.type()) && v.length() > 10) {
            throw new BusinessException("Code invalide");
        }
        String requete = switch (req.type()) {
            case "LIGNE" -> "update lignes_budget_projet set compte_sage = nullif(:v, '') where id = :id";
            case "JOURNAL" -> "update comptes_tresorerie set code_journal_sage = nullif(:v, '') where id = :id";
            case "PROJET" -> "update projets set code_analytique = nullif(:v, '') where id = :id";
            case "TRANCHES", "VIREMENTS", "CHARGES_SOCIALES", "FRAIS_BANCAIRES", "AUTRES" ->
                "insert into parametres_financiers (cle, valeur) values (:id, :v) "
                + "on conflict (cle) do update set valeur = excluded.valeur, updated_at = now()";
            default -> throw new BusinessException("Paramètre inconnu");
        };
        Object id = switch (req.type()) {
            case "TRANCHES", "VIREMENTS", "CHARGES_SOCIALES", "FRAIS_BANCAIRES", "AUTRES" -> "sage_compte_" + req.type().toLowerCase();
            default -> req.id();
        };
        if (id == null || em.createNativeQuery(requete).setParameter("v", v).setParameter("id", id).executeUpdate() == 0) {
            throw new BusinessException("Élément introuvable");
        }
    }

    /** Fichier produit, gardé dans le stockage. */
    public record Fichier(String nom, byte[] contenu) {
    }

    /** Exporte les opérations prêtes du mois, les marque exportées et renvoie le fichier. */
    public Fichier exporter(String moisTexte, User user) {
        ExportSage e = operations(moisTexte);
        List<OperationSage> pretes = e.lignes().stream().filter(l -> "PRETE".equals(l.etat())).toList();
        if (pretes.isEmpty()) {
            throw new BusinessException("Aucune opération prête à exporter pour ce mois");
        }
        byte[] contenu = SageCsv.generer(pretes);
        UUID id = UUID.randomUUID();
        String nom = "export-sage-" + e.mois() + "-" + id.toString().substring(0, 8) + ".csv";
        String chemin = "comptabilite/sage/" + nom;
        pieces.deposer(chemin, contenu, "text/csv");
        BigDecimal total = pretes.stream().map(o -> o.debit() != null ? o.debit() : o.credit()).reduce(BigDecimal.ZERO, BigDecimal::add);
        em.createNativeQuery("insert into sage_exports (id, periode, date_export, auteur_id, fichier_chemin, fichier_nom, nb_operations, montant_total) "
                + "values (:id, :p, now(), :u, :c, :n, :nb, :t)")
                .setParameter("id", id).setParameter("p", YearMonth.parse(e.mois()).atDay(1)).setParameter("u", user.getId())
                .setParameter("c", chemin).setParameter("n", nom).setParameter("nb", pretes.size()).setParameter("t", total).executeUpdate();
        em.createNativeQuery("update mouvements_tresorerie set export_sage_id = :e where id in (:ids) and export_sage_id is null")
                .setParameter("e", id).setParameter("ids", pretes.stream().map(OperationSage::id).toList()).executeUpdate();
        return new Fichier(nom, contenu);
    }
}
