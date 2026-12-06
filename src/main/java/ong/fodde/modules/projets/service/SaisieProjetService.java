package ong.fodde.modules.projets.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.projets.dto.ProjetRequest;
import ong.fodde.modules.projets.dto.ProjetRequest.IndicateurSaisi;
import ong.fodde.modules.projets.dto.ProjetRequest.LigneBudgetSaisie;
import ong.fodde.modules.projets.dto.ProjetRequest.ObjectifSaisi;
import ong.fodde.modules.projets.dto.ProjetResponse;
import ong.fodde.shared.exception.BusinessException;

/**
 * Formulaire « Nouveau projet » : programme (obligatoire), convention du bailleur, localités, lignes
 * du budget, objectifs et indicateurs, enregistrés avec la fiche en une seule transaction.
 *
 * <p>Un brouillon n'exige que le programme, le nom et les dates. « Créer le projet » exige aussi le
 * bailleur, la convention (numéro et montant) et au moins un objectif avec un indicateur.
 * Le budget du projet est le montant de la convention ; les lignes ne le dépassent pas.
 */
@Service
@Transactional
public class SaisieProjetService {

    /** Libellés des lignes du formulaire, par catégorie de lignes_budget_projet. */
    static final Map<String, String> LIGNES = Map.of(
            "PERSONNEL", "Personnel",
            "ACTIVITES", "Activités terrain",
            "EQUIPEMENT", "Équipements",
            "FONCTIONNEMENT", "Fonctionnement");
    private static final List<String> ORDRE_LIGNES = List.of("PERSONNEL", "ACTIVITES", "EQUIPEMENT", "FONCTIONNEMENT");
    static final List<String> FORMATS = List.of("Trimestriel", "Semestriel", "Annuel");
    private static final Map<String, String> FREQUENCE = Map.of(
            "Trimestriel", "TRIMESTRIELLE", "Semestriel", "SEMESTRIELLE", "Annuel", "ANNUELLE");

    private final ProjetService projets;
    private final EntityManager em;

    public SaisieProjetService(ProjetService projets, EntityManager em) {
        this.projets = projets;
        this.em = em;
    }

    public ProjetResponse creer(ProjetRequest req, User auteur) {
        controler(req);
        boolean brouillon = Boolean.TRUE.equals(req.brouillon());
        ProjetResponse cree = projets.creerProjet(req, auteur);
        UUID projetId = cree.id();
        em.flush();

        if (req.numeroConvention() != null && !req.numeroConvention().isBlank() && req.montantConvention() != null) {
            UUID bailleurId = (UUID) em.createNativeQuery(
                    "select bailleur_id from projet_bailleurs where projet_id = :p limit 1")
                    .setParameter("p", projetId).getResultList().stream().findFirst().map(o -> uuid(o)).orElse(null);
            if (bailleurId != null) {
                em.createNativeQuery("insert into financements (id, bailleur_id, projet_id, reference_convention, "
                        + "montant_accorde, devise, date_debut, date_fin, format_rapport, created_at, created_by, is_deleted) "
                        + "values (gen_random_uuid(), :b, :p, :ref, :m, 'XOF', :d, :f, :fmt, now(), :u, false)")
                        .setParameter("b", bailleurId).setParameter("p", projetId)
                        .setParameter("ref", req.numeroConvention().trim()).setParameter("m", req.montantConvention())
                        .setParameter("d", req.dateDebut()).setParameter("f", req.dateFin())
                        .setParameter("fmt", vide(req.formatRapport())).setParameter("u", auteur.getId())
                        .executeUpdate();
            }
        }

        if (req.localites() != null) {
            req.localites().stream().map(String::trim).filter(s -> !s.isEmpty()).distinct().forEach(l ->
                    em.createNativeQuery("insert into projet_localites (projet_id, localite) values (:p, :l)")
                            .setParameter("p", projetId).setParameter("l", l).executeUpdate());
        }

        if (req.lignesBudget() != null) {
            int ordre = 1;
            for (String cat : ORDRE_LIGNES) {
                BigDecimal m = req.lignesBudget().stream().filter(l -> cat.equals(l.categorie()))
                        .map(LigneBudgetSaisie::montant).filter(x -> x != null).reduce(BigDecimal.ZERO, BigDecimal::add);
                if (m.signum() > 0) {
                    em.createNativeQuery("insert into lignes_budget_projet (id, projet_id, intitule, categorie, montant, ordre) "
                            + "values (gen_random_uuid(), :p, :i, :c, :m, :o)")
                            .setParameter("p", projetId).setParameter("i", LIGNES.get(cat)).setParameter("c", cat)
                            .setParameter("m", m).setParameter("o", ordre++).executeUpdate();
                }
            }
        }

        if (req.objectifs() != null) {
            String frequence = FREQUENCE.getOrDefault(vide(req.formatRapport()), "TRIMESTRIELLE");
            String codeProjet = cree.code();
            int ordre = 1;
            int numero = 1;
            for (ObjectifSaisi o : req.objectifs()) {
                if (o == null || o.libelle() == null || o.libelle().isBlank()) {
                    continue;
                }
                UUID objectifId = UUID.randomUUID();
                em.createNativeQuery("insert into objectifs_specifiques (id, projet_id, libelle, ordre) values (:id, :p, :l, :o)")
                        .setParameter("id", objectifId).setParameter("p", projetId)
                        .setParameter("l", o.libelle().trim()).setParameter("o", ordre++).executeUpdate();
                for (IndicateurSaisi i : o.indicateurs() == null ? List.<IndicateurSaisi>of() : o.indicateurs()) {
                    if (i == null || i.libelle() == null || i.libelle().isBlank()) {
                        continue;
                    }
                    String code = codeIndicateur(codeProjet, numero++);
                    em.createNativeQuery("insert into indicateurs (id, code, libelle, unite, valeur_baseline, valeur_cible, "
                            + "valeur_atteinte, frequence_collecte, projet_id, objectif_id, niveau, type, created_at, created_by, is_deleted) "
                            + "values (gen_random_uuid(), :code, :l, :u, :b, :c, 0, cast(:f as frequence_collecte), :p, :o, "
                            + "cast('EFFET' as niveau_indicateur), cast('QUANTITATIF' as type_indicateur), now(), :auteur, false)")
                            .setParameter("code", code).setParameter("l", i.libelle().trim()).setParameter("u", vide(i.unite()))
                            .setParameter("b", i.reference()).setParameter("c", i.cible() == null ? BigDecimal.ZERO : i.cible())
                            .setParameter("f", frequence).setParameter("p", projetId).setParameter("o", objectifId)
                            .setParameter("auteur", auteur.getId()).executeUpdate();
                }
            }
        }
        return brouillon ? cree : projets.obtenirProjet(projetId);
    }

    /** Contrôles du formulaire ; le brouillon n'exige que le programme, le nom et les dates. */
    void controler(ProjetRequest req) {
        if (req.programmeId() == null) {
            throw new BusinessException("Le programme est obligatoire");
        }
        Number existe = (Number) em.createNativeQuery("select count(*) from programmes where id = :id")
                .setParameter("id", req.programmeId()).getSingleResult();
        if (existe.longValue() == 0) {
            throw new BusinessException("Programme introuvable");
        }
        if (req.formatRapport() != null && !req.formatRapport().isBlank() && !FORMATS.contains(req.formatRapport().trim())) {
            throw new BusinessException("Format de rapport inconnu");
        }
        BigDecimal lignes = req.lignesBudget() == null ? BigDecimal.ZERO : req.lignesBudget().stream()
                .map(LigneBudgetSaisie::montant).filter(m -> m != null).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (req.lignesBudget() != null && req.lignesBudget().stream().anyMatch(l -> l.montant() != null && l.montant().signum() < 0)) {
            throw new BusinessException("Un montant du budget ne peut pas être négatif");
        }
        if (req.montantConvention() != null && lignes.compareTo(req.montantConvention()) > 0) {
            throw new BusinessException("Le budget alloué dépasse le montant de la convention");
        }
        if (Boolean.TRUE.equals(req.brouillon())) {
            return;
        }
        if (req.numeroConvention() == null || req.numeroConvention().isBlank()) {
            throw new BusinessException("Le numéro de convention est obligatoire");
        }
        if (req.montantConvention() == null || req.montantConvention().signum() <= 0) {
            throw new BusinessException("Le montant de la convention doit être supérieur à 0");
        }
        if (!aUnObjectifAvecIndicateur(req.objectifs())) {
            throw new BusinessException("Il manque un objectif avec au moins un indicateur.");
        }
    }

    static boolean aUnObjectifAvecIndicateur(List<ObjectifSaisi> objectifs) {
        return objectifs != null && objectifs.stream().anyMatch(o -> o != null && o.libelle() != null && !o.libelle().isBlank()
                && o.indicateurs() != null && o.indicateurs().stream()
                        .anyMatch(i -> i != null && i.libelle() != null && !i.libelle().isBlank()));
    }

    /** Code d'indicateur « {code projet}-IND-nn », comme IndicateurService, dans la limite de 30 caractères. */
    private String codeIndicateur(String codeProjet, int depart) {
        String prefixe = codeProjet.length() > 23 ? codeProjet.substring(0, 23) : codeProjet;
        int n = depart;
        String code;
        do {
            code = prefixe + "-IND-" + String.format("%02d", n++);
        } while (((Number) em.createNativeQuery("select count(*) from indicateurs where code = :c")
                .setParameter("c", code).getSingleResult()).longValue() > 0);
        return code;
    }

    private static String vide(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static UUID uuid(Object o) {
        return o instanceof UUID u ? u : UUID.fromString(o.toString());
    }
}
