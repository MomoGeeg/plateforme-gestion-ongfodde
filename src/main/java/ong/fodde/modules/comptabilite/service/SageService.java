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
import ong.fodde.modules.comptabilite.dto.ComptaDtos.ExportSage;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.OperationSage;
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
                "select m.id, m.date_mouvement, c.code_journal_sage, coalesce(m.reference, a.numero), m.libelle, "
                + "case m.origine when 'TRANCHE' then nullif(cast(:tranches as varchar), '') when 'VIREMENT' then nullif(cast(:virements as varchar), '') else lb.compte_sage end, "
                + "coalesce(f.code_analytique, p.code_analytique), m.sortie, m.entree, "
                + "m.piece_chemin is not null or d.statut = 'JUSTIFIE', cast(se.date_export as date) "
                + "from mouvements_tresorerie m join comptes_tresorerie c on c.id = m.compte_id "
                + "left join appels_fonds a on a.id = m.appel_fonds_id left join decaissements_af d on d.id = m.decaissement_af_id "
                + "left join lignes_budget_projet lb on lb.id = m.ligne_budget_id left join financements f on f.id = lb.financement_id "
                + "left join projets p on p.id = coalesce(m.projet_id, lb.projet_id) left join sage_exports se on se.id = m.export_sage_id "
                + "where m.is_deleted = false and m.date_mouvement between :debut and :fin "
                + "order by m.date_mouvement, c.ordre_affichage, m.created_at")
                .setParameter("tranches", tranches).setParameter("virements", virements)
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
        return new ExportSage(ym.toString(), lignes.size(), pretes, sansJustif, sansCompte, lignes);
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
