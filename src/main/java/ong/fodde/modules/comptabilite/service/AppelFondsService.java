package ong.fodde.modules.comptabilite.service;

import static ong.fodde.modules.comptabilite.service.Sql.bool;
import static ong.fodde.modules.comptabilite.service.Sql.dec;
import static ong.fodde.modules.comptabilite.service.Sql.decOuZero;
import static ong.fodde.modules.comptabilite.service.Sql.entier;
import static ong.fodde.modules.comptabilite.service.Sql.instant;
import static ong.fodde.modules.comptabilite.service.Sql.jour;
import static ong.fodde.modules.comptabilite.service.Sql.nomUser;
import static ong.fodde.modules.comptabilite.service.Sql.str;
import static ong.fodde.modules.comptabilite.service.Sql.uuid;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.circuits.dto.CircuitDtos.LigneAValider;
import ong.fodde.modules.circuits.entity.EtapeDemande;
import ong.fodde.modules.circuits.entity.TypeCircuit;
import ong.fodde.modules.circuits.service.CircuitValidationService;
import ong.fodde.modules.circuits.service.CircuitValidationService.Avancement;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.AppelFiche;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.AppelResume;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.Compte;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.DemandeIntegrable;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.DemandeRef;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.Etape;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.LigneAppel;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.Piece;
import ong.fodde.shared.exception.BusinessException;

/**
 * Appels de fonds du comptable. Un appel couvre UN compte de trésorerie et ne reprend que des demandes
 * validées (sous-activités, missions, achats, factures de bons de commande) qui portent une ligne budgétaire.
 * Circuit : préparé par le comptable (BROUILLON), puis Validation RAF, puis Validation RP (moteur des
 * circuits, type APPEL_DE_FONDS) ; un renvoi le remet en BROUILLON. Numéro unique et séquentiel par compte
 * et par exercice : « ChildFund N°007-FY27 ».
 */
@Service
@Transactional
public class AppelFondsService {

    static final Set<String> ORIGINES = Set.of("SOUS_ACTIVITE", "MISSION", "ACHAT", "FACTURE");
    static final Set<String> MODES = Set.of("ESPECES", "CHEQUE", "VIREMENT");

    /** Une demande est déjà prise si elle figure dans un appel non rejeté. */
    private static final String DEJA_PRISE = "exists (select 1 from lignes_appel_fonds l join appels_fonds a on a.id = l.appel_fonds_id "
            + "where l.origine = '%s' and l.origine_id = %s and l.is_deleted = false and a.is_deleted = false "
            + "and a.statut not in ('REJETE', 'ANNULE'))";

    private final EntityManager em;
    private final ComptesService comptes;
    private final CircuitValidationService circuit;

    public AppelFondsService(EntityManager em, ComptesService comptes, CircuitValidationService circuit) {
        this.em = em;
        this.comptes = comptes;
        this.circuit = circuit;
    }

    // ── Demandes validées à intégrer ────────────────────────────────────────

    /** Demandes validées, avec une ligne budgétaire, qui ne sont dans aucun appel de fonds. Plus anciennes d'abord. */
    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public List<DemandeIntegrable> demandesIntegrables(LocalDate aujourdhui) {
        String sql = "select x.origine, x.id, x.ref, x.objet, x.demandeur, x.projet, " + ComptesService.IMPUTATION + ", lb.id, "
                + "coalesce(x.compte_force, " + ComptesService.COMPTE_DE_LIGNE + "), x.montant, x.validee from ("
                // Sous-activités validées par la RAF.
                + "select 'SOUS_ACTIVITE' origine, s.id, s.code ref, s.titre objet, " + nomUser("u") + " demandeur, "
                + "coalesce(p.nom_court, p.titre) projet, s.ligne_budget_id, cast(null as uuid) compte_force, "
                + "(select coalesce(sum(l.montant), 0) from sous_activite_lignes l where l.activite_id = s.id and l.is_deleted = false) montant, "
                + "cast(coalesce(s.date_validation, s.updated_at) as date) validee "
                + "from activites s join projets p on p.id = s.projet_id left join users u on u.id = coalesce(s.responsable_id, s.created_by) "
                + "where s.parent_id is not null and s.is_deleted = false and s.statut_validation = 'VALIDEE_RAF' "
                + "and s.ligne_budget_id is not null and not " + String.format(DEJA_PRISE, "SOUS_ACTIVITE", "s.id")
                // Missions validées.
                + " union all select 'MISSION', m.id, m.reference, m.motif, " + nomUser("u") + ", coalesce(p.nom_court, p.titre), "
                + "m.ligne_budget_id, null, m.budget_estime, "
                + "cast(coalesce((select max(e.decide_le) from etape_demande e where e.type_demande = 'MISSION' and e.demande_id = m.id "
                + "and e.statut = 'VALIDEE'), m.created_at) as date) "
                + "from missions m join projets p on p.id = m.projet_id left join users u on u.id = m.created_by "
                + "where cast(m.statut as text) in ('VALIDEE', 'PRETE') and m.ligne_budget_id is not null "
                + "and not " + String.format(DEJA_PRISE, "MISSION", "m.id")
                // Demandes d'achat approuvées sans pro forma (sinon c'est la facture du bon de commande qui est payée).
                + " union all select 'ACHAT', a.id, coalesce(a.reference, a.code_actif), a.designation, " + nomUser("u") + ", "
                + "coalesce(p.nom_court, p.titre), a.ligne_budget_id, null, a.valeur, "
                + "cast(coalesce((select max(e.decide_le) from etape_demande e where e.type_demande = 'ACHAT' and e.demande_id = a.id "
                + "and e.phase = 'DEMANDE' and e.statut = 'VALIDEE'), a.created_at) as date) "
                + "from acquisitions a join projets p on p.id = a.projet_id left join users u on u.id = a.soumis_par_id "
                + "where cast(a.statut as text) = 'APPROUVEE' and a.ligne_budget_id is not null "
                + "and not exists (select 1 from demandes_proforma pf where pf.acquisition_id = a.id and pf.is_deleted = false) "
                + "and not " + String.format(DEJA_PRISE, "ACHAT", "a.id")
                // Factures des bons de commande.
                + " union all select 'FACTURE', bc.id, bc.numero, 'Règlement ' || fo.nom, " + nomUser("u") + ", "
                + "coalesce(p.nom_court, p.titre), bc.ligne_budget_id, bc.compte_id, bc.total_ttc, coalesce(bc.facture_date, bc.date_livraison) "
                + "from bons_commande bc join fournisseurs fo on fo.id = bc.fournisseur_id left join projets p on p.id = bc.projet_id "
                + "left join users u on u.id = bc.created_by "
                + "where bc.is_deleted = false and bc.statut = 'FACTURE' and bc.ligne_budget_id is not null "
                + "and not " + String.format(DEJA_PRISE, "FACTURE", "bc.id")
                + ") x" + ComptesService.joinImputation("x.ligne_budget_id")
                + " where x.montant > 0 order by x.validee, x.ref";
        List<Object[]> lignes = em.createNativeQuery(sql).getResultList();
        Map<UUID, String> nomsComptes = new LinkedHashMap<>();
        comptes.comptes().forEach(c -> nomsComptes.put(c.id(), c.nom()));
        return lignes.stream().map(r -> {
            LocalDate validee = jour(r[10]);
            UUID compte = uuid(r[8]);
            return new DemandeIntegrable(str(r[0]), uuid(r[1]), str(r[2]), str(r[3]), str(r[4]), str(r[5]), str(r[6]),
                    uuid(r[7]), compte, nomsComptes.get(compte), dec(r[9]), validee,
                    validee == null ? 0 : Math.max(0, ChronoUnit.DAYS.between(validee, aujourdhui)));
        }).toList();
    }

    private DemandeIntegrable integrable(DemandeRef ref) {
        if (ref == null || ref.id() == null || !ORIGINES.contains(ref.origine())) {
            throw new BusinessException("Demande invalide");
        }
        return demandesIntegrables(LocalDate.now()).stream()
                .filter(d -> d.origine().equals(ref.origine()) && d.id().equals(ref.id()))
                .findFirst()
                .orElseThrow(() -> new BusinessException(
                        "Cette demande n'est pas validée, n'a pas de ligne budgétaire ou figure déjà dans un appel de fonds"));
    }

    // ── Liste et fiche ──────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public List<AppelResume> appels() {
        List<Object[]> lignes = em.createNativeQuery(
                "select a.id, a.numero, a.compte_id, c.nom_court, a.date_appel, "
                + "(select count(*) from lignes_appel_fonds l where l.appel_fonds_id = a.id and l.is_deleted = false), a.montant, a.statut "
                + "from appels_fonds a join comptes_tresorerie c on c.id = a.compte_id "
                + "where a.is_deleted = false and a.compte_id is not null "
                + "order by a.date_appel desc, a.numero desc").getResultList();
        return lignes.stream().map(r -> new AppelResume(uuid(r[0]), str(r[1]), uuid(r[2]), str(r[3]), jour(r[4]),
                entier(r[5]), dec(r[6]), str(r[7]))).toList();
    }

    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public AppelFiche fiche(UUID id) {
        Object[] a = entete(id);
        UUID compteId = uuid(a[2]);
        Compte compte = comptes.compte(compteId);
        String statut = str(a[5]);
        int seuil = comptes.parametreEntier("seuil_solde_budget_pct", 20);

        List<Object[]> rows = em.createNativeQuery(
                "select l.id, l.ordre, l.origine, l.origine_id, "
                + "case l.origine when 'SOUS_ACTIVITE' then (select s.code from activites s where s.id = l.origine_id) "
                + "  when 'MISSION' then (select m.reference from missions m where m.id = l.origine_id) "
                + "  when 'ACHAT' then (select coalesce(q.reference, q.code_actif) from acquisitions q where q.id = l.origine_id) "
                + "  else (select bc.numero || coalesce(' · facture ' || bc.facture_numero, '') from bons_commande bc where bc.id = l.origine_id) end, "
                + "l.objet, " + ComptesService.IMPUTATION + ", l.beneficiaire, l.solde_budget_avant, l.montant, l.mode_decaissement, "
                + "exists (select 1 from decaissements_af d where d.ligne_appel_fonds_id = l.id), lb.montant "
                + "from lignes_appel_fonds l" + ComptesService.joinImputation("l.ligne_budget_id")
                + "where l.appel_fonds_id = :id and l.is_deleted = false order by l.ordre")
                .setParameter("id", id).getResultList();
        List<LigneAppel> lignes = new ArrayList<>();
        List<Piece> pieces = new ArrayList<>();
        for (Object[] r : rows) {
            BigDecimal avant = dec(r[8]);
            BigDecimal montant = dec(r[9]);
            BigDecimal apres = avant == null ? null : avant.subtract(montant);
            String origine = str(r[2]);
            String ref = str(r[4]);
            lignes.add(new LigneAppel(uuid(r[0]), entier(r[1]), origine, uuid(r[3]), ref, str(r[5]), str(r[6]),
                    str(r[7]), avant, montant, apres, Montants.soldeFaible(apres, dec(r[12]), seuil), str(r[10]), bool(r[11])));
            pieces.add(new Piece(libellePiece(origine, ref), origine, uuid(r[3])));
        }
        BigDecimal montant = lignes.stream().map(LigneAppel::montant).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal solde = compte.solde();
        return new AppelFiche(id, str(a[1]), compteId, compte.nom(), compte.banque(), jour(a[3]), str(a[4]), statut,
                str(a[6]), solde, montant, solde == null ? null : solde.subtract(montant), lignes,
                Montants.enLettres(montant), etapes(id, a, statut), pieces, "BROUILLON".equals(statut));
    }

    private static String libellePiece(String origine, String ref) {
        String r = ref == null ? "" : " " + ref;
        return switch (origine) {
            case "SOUS_ACTIVITE" -> "Fiche de sous-activité" + r;
            case "MISSION" -> "Ordre de mission" + r;
            case "ACHAT" -> "Demande d'achat" + r;
            default -> "Bon de commande" + r;
        };
    }

    /** Préparation → Validation RAF → Validation RP → Décaissement. */
    @SuppressWarnings("unchecked")
    private List<Etape> etapes(UUID id, Object[] a, String statut) {
        List<Etape> etapes = new ArrayList<>();
        etapes.add(new Etape("Préparation", "FAIT", str(a[4]), instant(a[3])));
        List<Object[]> rows = em.createNativeQuery(
                "select e.ordre, e.statut, " + nomUser("u") + ", e.decide_le from etape_demande e "
                + "left join users u on u.id = e.decide_par "
                + "where e.type_demande = 'APPEL_DE_FONDS' and e.demande_id = :id and e.phase = 'DEMANDE' "
                + "order by e.created_at, e.ordre").setParameter("id", id).getResultList();
        Map<Integer, Object[]> parOrdre = new LinkedHashMap<>();
        rows.forEach(r -> parOrdre.put(entier(r[0]), r));
        etapes.add(etapeCircuit("Validation RAF", parOrdre.get(1), statut));
        etapes.add(etapeCircuit("Validation RP", parOrdre.get(2), statut));
        Object paye = em.createNativeQuery(
                "select max(d.date_paiement) from decaissements_af d join lignes_appel_fonds l on l.id = d.ligne_appel_fonds_id "
                + "where l.appel_fonds_id = :id").setParameter("id", id).getSingleResult();
        String etat = "DECAISSE".equals(statut) ? "FAIT"
                : "VALIDE".equals(statut) || "DECAISSE_PARTIEL".equals(statut) ? "EN_COURS" : "A_VENIR";
        etapes.add(new Etape("Décaissement", etat, null, "A_VENIR".equals(etat) ? null : instant(paye)));
        return etapes;
    }

    private static Etape etapeCircuit(String libelle, Object[] r, String statutAppel) {
        if (r == null || "BROUILLON".equals(statutAppel)) {
            return new Etape(libelle, "A_VENIR", null, null);
        }
        String s = str(r[1]);
        if ("VALIDEE".equals(s) || "SAUTEE".equals(s)) {
            return new Etape(libelle, "FAIT", str(r[2]), instant(r[3]));
        }
        return new Etape(libelle, "EN_ATTENTE".equals(s) ? "EN_COURS" : "A_VENIR", null, null);
    }

    /** id, numero, compte_id, date_appel, préparé par, statut, motif_rejet, exercice. */
    private Object[] entete(UUID id) {
        @SuppressWarnings("unchecked")
        List<Object[]> r = em.createNativeQuery(
                "select a.id, a.numero, a.compte_id, a.date_appel, " + nomUser("u") + ", a.statut, a.motif_rejet, a.exercice "
                + "from appels_fonds a left join users u on u.id = a.prepare_par "
                + "where a.id = :id and a.is_deleted = false and a.compte_id is not null").setParameter("id", id).getResultList();
        if (r.isEmpty()) {
            throw new BusinessException("Appel de fonds introuvable");
        }
        return r.get(0);
    }

    // ── Préparation ─────────────────────────────────────────────────────────

    /** Crée un appel en brouillon avec les demandes choisies, toutes sur le même compte. */
    public UUID creer(List<DemandeRef> demandes, User user) {
        if (demandes == null || demandes.isEmpty()) {
            throw new BusinessException("Sélectionnez au moins une demande validée");
        }
        List<DemandeIntegrable> choisies = demandes.stream().map(this::integrable).toList();
        UUID compteId = choisies.get(0).compteId();
        if (compteId == null || choisies.stream().anyMatch(d -> !compteId.equals(d.compteId()))) {
            throw new BusinessException("Une seule banque par appel de fonds");
        }
        Object[] c = (Object[]) em.createNativeQuery(
                "select coalesce(prefixe_numero, nom_court), format_exercice, mois_debut_exercice from comptes_tresorerie where id = :id")
                .setParameter("id", compteId).getSingleResult();
        LocalDate aujourdhui = LocalDate.now();
        String exercice = Montants.exercice(aujourdhui, str(c[1]), entier(c[2]));
        // Verrou du compte : deux créations simultanées n'obtiennent pas le même numéro.
        em.createNativeQuery("select id from comptes_tresorerie where id = :id for update").setParameter("id", compteId).getResultList();
        int ordre = entier(em.createNativeQuery(
                "select coalesce(max(numero_ordre), 0) + 1 from appels_fonds where compte_id = :c and exercice = :e")
                .setParameter("c", compteId).setParameter("e", exercice).getSingleResult());
        UUID id = UUID.randomUUID();
        em.createNativeQuery("insert into appels_fonds (id, numero, compte_id, exercice, numero_ordre, date_appel, statut, montant, "
                + "prepare_par, created_by, created_at, is_deleted) values (:id, :numero, :compte, :exercice, :ordre, :date, 'BROUILLON', 0, "
                + ":user, :user, now(), false)")
                .setParameter("id", id).setParameter("numero", Montants.numeroAppel(str(c[0]), ordre, exercice))
                .setParameter("compte", compteId).setParameter("exercice", exercice).setParameter("ordre", ordre)
                .setParameter("date", aujourdhui).setParameter("user", user.getId()).executeUpdate();
        choisies.forEach(d -> insererLigne(id, d));
        recalculer(id);
        return id;
    }

    public void ajouterLigne(UUID id, DemandeRef ref) {
        Object[] a = brouillon(id);
        DemandeIntegrable d = integrable(ref);
        if (!uuid(a[2]).equals(d.compteId())) {
            throw new BusinessException("Une seule banque par appel de fonds : cette demande relève du compte " + d.compte());
        }
        insererLigne(id, d);
        recalculer(id);
    }

    public void retirerLigne(UUID id, UUID ligneId) {
        brouillon(id);
        int n = em.createNativeQuery("delete from lignes_appel_fonds where id = :l and appel_fonds_id = :a")
                .setParameter("l", ligneId).setParameter("a", id).executeUpdate();
        if (n == 0) {
            throw new BusinessException("Ligne introuvable");
        }
        recalculer(id);
    }

    public void changerMode(UUID id, UUID ligneId, String mode) {
        if (!MODES.contains(mode)) {
            throw new BusinessException("Mode de décaissement invalide");
        }
        Object[] a = entete(id);
        String statut = str(a[5]);
        if (!"BROUILLON".equals(statut) && !"VALIDE".equals(statut) && !"DECAISSE_PARTIEL".equals(statut)) {
            throw new BusinessException("Le mode ne se change plus à ce stade");
        }
        int n = em.createNativeQuery("update lignes_appel_fonds set mode_decaissement = :m, updated_at = now() "
                + "where id = :l and appel_fonds_id = :a and not exists (select 1 from decaissements_af d where d.ligne_appel_fonds_id = :l)")
                .setParameter("m", mode).setParameter("l", ligneId).setParameter("a", id).executeUpdate();
        if (n == 0) {
            throw new BusinessException("Ligne introuvable ou déjà payée");
        }
    }

    private void insererLigne(UUID appelId, DemandeIntegrable d) {
        BigDecimal soldeAvant = d.ligneBudgetId() == null ? null : decOuZero(em.createNativeQuery(
                "select lb.montant - coalesce((select sum(l.montant) from lignes_appel_fonds l join appels_fonds a on a.id = l.appel_fonds_id "
                + "where l.ligne_budget_id = lb.id and l.is_deleted = false and a.is_deleted = false "
                + "and a.statut not in ('REJETE', 'ANNULE')), 0) from lignes_budget_projet lb where lb.id = :lb")
                .setParameter("lb", d.ligneBudgetId()).getSingleResult());
        String mode = "FACTURE".equals(d.origine()) || "ACHAT".equals(d.origine()) ? "CHEQUE" : "ESPECES";
        em.createNativeQuery("insert into lignes_appel_fonds (id, appel_fonds_id, ordre, origine, origine_id, objet, beneficiaire, "
                + "ligne_budget_id, solde_budget_avant, montant, mode_decaissement) values (gen_random_uuid(), :a, "
                + "(select coalesce(max(ordre), 0) + 1 from lignes_appel_fonds where appel_fonds_id = :a), :o, :oid, :objet, :benef, "
                + ":lb, :avant, :montant, :mode)")
                .setParameter("a", appelId).setParameter("o", d.origine()).setParameter("oid", d.id())
                .setParameter("objet", d.objet()).setParameter("benef", d.demandeur())
                .setParameter("lb", d.ligneBudgetId()).setParameter("avant", soldeAvant)
                .setParameter("montant", d.montant()).setParameter("mode", mode).executeUpdate();
    }

    private void recalculer(UUID id) {
        em.createNativeQuery("update appels_fonds set montant = (select coalesce(sum(montant), 0) from lignes_appel_fonds "
                + "where appel_fonds_id = :id and is_deleted = false), updated_at = now() where id = :id")
                .setParameter("id", id).executeUpdate();
    }

    private Object[] brouillon(UUID id) {
        Object[] a = entete(id);
        if (!"BROUILLON".equals(str(a[5]))) {
            throw new BusinessException("Seul un appel de fonds en brouillon se modifie");
        }
        return a;
    }

    // ── Circuit ─────────────────────────────────────────────────────────────

    public void soumettre(UUID id, User user) {
        brouillon(id);
        long n = Sql.lng(em.createNativeQuery("select count(*) from lignes_appel_fonds where appel_fonds_id = :id and is_deleted = false")
                .setParameter("id", id).getSingleResult());
        if (n == 0) {
            throw new BusinessException("Ajoutez au moins une demande validée");
        }
        List<EtapeDemande> attente = circuit.ouvrir(TypeCircuit.APPEL_DE_FONDS, id, user, "DEMANDE");
        em.createNativeQuery("update appels_fonds set statut = :s, soumis_le = now(), motif_rejet = null, updated_at = now() where id = :id")
                .setParameter("s", statutDe(attente)).setParameter("id", id).executeUpdate();
    }

    public void valider(UUID id, User user) {
        String statut = str(entete(id)[5]);
        if (!statut.startsWith("VALIDATION_")) {
            throw new BusinessException("Cet appel de fonds n'attend pas de validation");
        }
        Avancement av = circuit.valider(TypeCircuit.APPEL_DE_FONDS, id, user, null);
        if (av.terminee()) {
            em.createNativeQuery("update appels_fonds set statut = 'VALIDE', valide_le = now(), updated_at = now() where id = :id")
                    .setParameter("id", id).executeUpdate();
        } else {
            em.createNativeQuery("update appels_fonds set statut = :s, updated_at = now() where id = :id")
                    .setParameter("s", statutDe(av.enAttente())).setParameter("id", id).executeUpdate();
        }
    }

    /** Renvoi au comptable, motif obligatoire : l'appel repasse en brouillon. */
    public void renvoyer(UUID id, String motif, User user) {
        circuit.renvoyer(TypeCircuit.APPEL_DE_FONDS, id, user, motif);
        em.createNativeQuery("update appels_fonds set statut = 'BROUILLON', motif_rejet = :m, updated_at = now() where id = :id")
                .setParameter("m", motif.trim()).setParameter("id", id).executeUpdate();
    }

    private static String statutDe(List<EtapeDemande> attente) {
        return attente.stream().anyMatch(e -> "ROLE_RAF".equals(e.getRoleValideur())) ? "VALIDATION_RAF" : "VALIDATION_RP";
    }

    @Transactional(readOnly = true)
    public Optional<LigneAValider> ligneAValider(UUID id) {
        @SuppressWarnings("unchecked")
        List<Object[]> r = em.createNativeQuery(
                "select a.numero, c.nom_court, " + nomUser("u") + ", a.montant, coalesce(a.soumis_le, a.created_at) "
                + "from appels_fonds a join comptes_tresorerie c on c.id = a.compte_id left join users u on u.id = a.prepare_par "
                + "where a.id = :id").setParameter("id", id).getResultList();
        if (r.isEmpty()) {
            return Optional.empty();
        }
        Object[] x = r.get(0);
        LocalDateTime recue = instant(x[4]);
        return Optional.of(new LigneAValider(str(x[0]), "Appel de fonds · compte " + str(x[1]), str(x[2]), null, dec(x[3]), null, recue));
    }
}
