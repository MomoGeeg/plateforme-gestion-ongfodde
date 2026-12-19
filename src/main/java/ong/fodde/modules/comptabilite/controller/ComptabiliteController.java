package ong.fodde.modules.comptabilite.controller;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.AppelFiche;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.AppelResume;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.BonFiche;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.BonResume;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.Compte;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.Compteurs;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.ConsulterRequest;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.CreerAppelRequest;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.CreerBonRequest;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.CreerProformaRequest;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.DecaissementsPage;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.DemandeIntegrable;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.DemandeRef;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.EnregistrerOperationRequest;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.ExportSage;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.Fournisseur;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.ModeRequest;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.MoisRequest;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.MouvementRequest;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.MouvementsPage;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.OperationReleveRequest;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.ParametreSageRequest;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.ParametresSage;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.PointerRequest;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.ProformaFiche;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.ProformaResume;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.ProjetBudget;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.Rapprochement;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.RapprochementRequest;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.RetenirRequest;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.SoldeReleveRequest;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.TableauBord;
import ong.fodde.modules.comptabilite.dto.ComptaDtos.VirementRequest;
import ong.fodde.modules.comptabilite.service.AchatService;
import ong.fodde.modules.comptabilite.service.AppelFondsService;
import ong.fodde.modules.comptabilite.service.ComptesService;
import ong.fodde.modules.comptabilite.service.DecaissementService;
import ong.fodde.modules.comptabilite.service.SageService;
import ong.fodde.modules.comptabilite.service.TableauBordComptaService;
import ong.fodde.modules.comptabilite.service.TresorerieComptaService;

/**
 * Espace Comptabilité : appels de fonds, décaissements, achats, trésorerie, rapprochement, export Sage.
 * Comptable, RAF et administrateur. Les validations des circuits passent par /api/circuits.
 */
@RestController
@RequestMapping("/api/comptabilite")
@PreAuthorize("hasAnyAuthority('ROLE_COMPTABLE', 'ROLE_RAF', 'ROLE_ADMIN')")
public class ComptabiliteController {

    private final ComptesService comptes;
    private final AppelFondsService appels;
    private final DecaissementService decaissements;
    private final AchatService achats;
    private final TresorerieComptaService tresorerie;
    private final SageService sage;
    private final TableauBordComptaService tableau;

    public ComptabiliteController(ComptesService comptes, AppelFondsService appels, DecaissementService decaissements,
                                  AchatService achats, TresorerieComptaService tresorerie, SageService sage,
                                  TableauBordComptaService tableau) {
        this.comptes = comptes;
        this.appels = appels;
        this.decaissements = decaissements;
        this.achats = achats;
        this.tresorerie = tresorerie;
        this.sage = sage;
        this.tableau = tableau;
    }

    // ── Accueil ─────────────────────────────────────────────────────────────

    @GetMapping("/tableau-de-bord")
    public TableauBord tableauDeBord() {
        return tableau.tableau(LocalDate.now());
    }

    @GetMapping("/compteurs")
    public Compteurs compteurs() {
        return tableau.compteurs(LocalDate.now());
    }

    @GetMapping("/comptes")
    public List<Compte> comptes() {
        return comptes.comptes();
    }

    /** Projets et lignes budgétaires proposés dans les formulaires. */
    @GetMapping("/projets")
    public List<ProjetBudget> projets() {
        return comptes.projets();
    }

    // ── Appels de fonds ─────────────────────────────────────────────────────

    @GetMapping("/demandes-integrables")
    public List<DemandeIntegrable> demandesIntegrables() {
        return appels.demandesIntegrables(LocalDate.now());
    }

    @GetMapping("/appels")
    public List<AppelResume> appels() {
        return appels.appels();
    }

    /** Lu aussi par les valideurs du circuit (RP). */
    @GetMapping("/appels/{id}")
    @PreAuthorize("hasAnyAuthority('ROLE_COMPTABLE', 'ROLE_RAF', 'ROLE_RESPONSABLE_PROGRAMMES', 'ROLE_SE', 'ROLE_ADMIN')")
    public AppelFiche appel(@PathVariable UUID id) {
        return appels.fiche(id);
    }

    @PostMapping("/appels")
    public Map<String, UUID> creerAppel(@RequestBody CreerAppelRequest req, @AuthenticationPrincipal User user) {
        return Map.of("id", appels.creer(req == null ? null : req.demandes(), user));
    }

    @PostMapping("/appels/{id}/lignes")
    public AppelFiche ajouterLigne(@PathVariable UUID id, @RequestBody DemandeRef ref) {
        appels.ajouterLigne(id, ref);
        return appels.fiche(id);
    }

    @DeleteMapping("/appels/{id}/lignes/{ligneId}")
    public AppelFiche retirerLigne(@PathVariable UUID id, @PathVariable UUID ligneId) {
        appels.retirerLigne(id, ligneId);
        return appels.fiche(id);
    }

    @PatchMapping("/appels/{id}/lignes/{ligneId}")
    public AppelFiche changerMode(@PathVariable UUID id, @PathVariable UUID ligneId, @RequestBody ModeRequest req) {
        appels.changerMode(id, ligneId, req == null ? null : req.mode());
        return appels.fiche(id);
    }

    @PostMapping("/appels/{id}/soumettre")
    public AppelFiche soumettre(@PathVariable UUID id, @AuthenticationPrincipal User user) {
        appels.soumettre(id, user);
        return appels.fiche(id);
    }

    // ── Décaissements ───────────────────────────────────────────────────────

    @GetMapping("/decaissements")
    public DecaissementsPage decaissements(@RequestParam(defaultValue = "A_PAYER") String onglet) {
        return decaissements.page(onglet, LocalDate.now());
    }

    @PostMapping(value = "/decaissements/{ligneId}/payer", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, UUID> payer(@PathVariable UUID ligneId, @RequestParam UUID compteId, @RequestParam String mode,
                                   @RequestParam(required = false) String reference,
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                   @RequestPart(required = false) MultipartFile piece, @AuthenticationPrincipal User user) {
        return Map.of("id", decaissements.payer(ligneId, compteId, mode, reference, date, piece, user));
    }

    @PostMapping(value = "/decaissements/paiements/{id}/justifier", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Void> justifier(@PathVariable UUID id, @RequestPart(required = false) MultipartFile justificatif,
                                          @AuthenticationPrincipal User user) {
        decaissements.justifier(id, justificatif, user);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/decaissements/paiements/{id}/piece")
    public ResponseEntity<byte[]> piecePaiement(@PathVariable UUID id) {
        DecaissementService.Fichier f = decaissements.piece(id);
        return fichier(f.nom(), f.type(), f.contenu());
    }

    // ── Fournisseurs et pro forma ───────────────────────────────────────────

    @GetMapping("/fournisseurs")
    public List<Fournisseur> fournisseurs() {
        return achats.fournisseurs();
    }

    @PostMapping("/fournisseurs")
    public Map<String, UUID> creerFournisseur(@RequestBody Fournisseur f) {
        return Map.of("id", achats.creerFournisseur(f));
    }

    @GetMapping("/proformas")
    public List<ProformaResume> proformas() {
        return achats.proformas();
    }

    @GetMapping("/proformas/{id}")
    public ProformaFiche proforma(@PathVariable UUID id) {
        return achats.proforma(id);
    }

    @PostMapping("/proformas")
    public Map<String, UUID> creerProforma(@RequestBody CreerProformaRequest req, @AuthenticationPrincipal User user) {
        return Map.of("id", achats.creerProforma(req, user));
    }

    @PostMapping("/proformas/{id}/fournisseurs")
    public ProformaFiche consulter(@PathVariable UUID id, @RequestBody ConsulterRequest req) {
        achats.consulter(id, req == null ? null : req.fournisseurId());
        return achats.proforma(id);
    }

    @PostMapping("/proformas/{id}/envoyer")
    public ProformaFiche envoyer(@PathVariable UUID id) {
        achats.envoyer(id);
        return achats.proforma(id);
    }

    @PostMapping(value = "/proformas/{id}/offres/{offreId}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ProformaFiche recevoirOffre(@PathVariable UUID id, @PathVariable UUID offreId, @RequestParam BigDecimal montant,
                                       @RequestParam(required = false) Integer delaiJours,
                                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                       @RequestPart(required = false) MultipartFile piece) {
        achats.recevoirOffre(id, offreId, montant, delaiJours, date, piece);
        return achats.proforma(id);
    }

    @GetMapping("/proformas/offres/{offreId}/piece")
    public ResponseEntity<byte[]> pieceOffre(@PathVariable UUID offreId) {
        DecaissementService.Fichier f = achats.pieceOffre(offreId);
        return fichier(f.nom(), f.type(), f.contenu());
    }

    @PutMapping("/proformas/{id}/retenue")
    public ProformaFiche retenir(@PathVariable UUID id, @RequestBody RetenirRequest req) {
        achats.retenir(id, req == null ? null : req.offreId(), req == null ? null : req.motif());
        return achats.proforma(id);
    }

    @PostMapping("/proformas/{id}/bon-commande")
    public Map<String, UUID> creerBon(@PathVariable UUID id, @RequestBody(required = false) CreerBonRequest req,
                                      @AuthenticationPrincipal User user) {
        return Map.of("id", achats.creerBon(id, req, user));
    }

    // ── Bons de commande ────────────────────────────────────────────────────

    @GetMapping("/bons")
    public List<BonResume> bons() {
        return achats.bons(LocalDate.now());
    }

    /** Lu aussi par les valideurs du circuit (Directeur exécutif). */
    @GetMapping("/bons/{id}")
    @PreAuthorize("hasAnyAuthority('ROLE_COMPTABLE', 'ROLE_RAF', 'ROLE_RESPONSABLE_PROGRAMMES', 'ROLE_SE', 'ROLE_ADMIN')")
    public BonFiche bon(@PathVariable UUID id) {
        return achats.bon(id);
    }

    @PostMapping(value = "/bons/{id}/livraison", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public BonFiche livrer(@PathVariable UUID id,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                           @RequestPart(required = false) MultipartFile bonLivraison) {
        achats.livrer(id, date, bonLivraison);
        return achats.bon(id);
    }

    @PostMapping(value = "/bons/{id}/facture", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public BonFiche facturer(@PathVariable UUID id, @RequestParam String numero,
                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                             @RequestPart(required = false) MultipartFile facture) {
        achats.facturer(id, numero, date, facture);
        return achats.bon(id);
    }

    @PostMapping(value = "/bons/{id}/bon-signe", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public BonFiche bonSigne(@PathVariable UUID id, @RequestPart MultipartFile fichier) {
        achats.joindreBonSigne(id, fichier);
        return achats.bon(id);
    }

    @GetMapping("/bons/{id}/documents/{type}")
    public ResponseEntity<byte[]> documentBon(@PathVariable UUID id, @PathVariable String type) {
        DecaissementService.Fichier f = achats.document(id, type);
        return fichier(f.nom(), f.type(), f.contenu());
    }

    // ── Mouvements et virements ─────────────────────────────────────────────

    @GetMapping("/mouvements")
    public MouvementsPage mouvements(@RequestParam(required = false) UUID compteId,
                                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
                                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate au,
                                     @RequestParam(required = false) String origine,
                                     @RequestParam(required = false) String sens,
                                     @RequestParam(required = false) String q,
                                     @RequestParam(defaultValue = "1") int page,
                                     @RequestParam(defaultValue = "20") int taille) {
        return tresorerie.mouvements(compteId, du, au, origine, sens, q, page, taille);
    }

    @PostMapping("/mouvements")
    public Map<String, UUID> creerMouvement(@RequestBody MouvementRequest req, @AuthenticationPrincipal User user) {
        return Map.of("id", tresorerie.creerMouvement(req, user));
    }

    @PostMapping(value = "/virements", consumes = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, UUID> virement(@RequestBody VirementRequest req, @AuthenticationPrincipal User user) {
        return Map.of("id", tresorerie.virement(req, null, user));
    }

    /** Même virement, avec l'ordre de virement signé. */
    @PostMapping(value = "/virements", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, UUID> virementAvecOrdre(@RequestParam UUID debitId, @RequestParam UUID creditId, @RequestParam BigDecimal montant,
                                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                               @RequestParam(required = false) String motif, @RequestParam(required = false) String reference,
                                               @RequestPart(required = false) MultipartFile ordre, @AuthenticationPrincipal User user) {
        return Map.of("id", tresorerie.virement(new VirementRequest(debitId, creditId, montant, date, motif, reference), ordre, user));
    }

    // ── Rapprochement ───────────────────────────────────────────────────────

    @GetMapping("/rapprochement")
    public Rapprochement rapprochement(@RequestParam UUID compteId, @RequestParam String mois) {
        return tresorerie.rapprochement(compteId, mois);
    }

    @PutMapping("/rapprochement/solde")
    public Rapprochement solde(@RequestBody SoldeReleveRequest req) {
        return tresorerie.saisirSolde(req.compteId(), req.mois(), req.solde());
    }

    @PutMapping("/rapprochement/pointage")
    public Rapprochement pointer(@RequestBody PointerRequest req) {
        return tresorerie.pointer(req.compteId(), req.mois(), req.mouvementId(), req.pointe());
    }

    @PostMapping("/rapprochement/operations")
    public Rapprochement ajouterOperation(@RequestBody OperationReleveRequest req) {
        return tresorerie.ajouterOperation(req);
    }

    @PostMapping("/rapprochement/operations/{id}/enregistrer")
    public Rapprochement enregistrerOperation(@PathVariable UUID id, @RequestBody(required = false) EnregistrerOperationRequest req,
                                              @AuthenticationPrincipal User user) {
        return tresorerie.enregistrerOperation(id, req == null ? null : req.origine(), user);
    }

    @PostMapping("/rapprochement/valider")
    public Rapprochement valider(@RequestBody RapprochementRequest req, @AuthenticationPrincipal User user) {
        return tresorerie.valider(req.compteId(), req.mois(), user);
    }

    // ── Export Sage ─────────────────────────────────────────────────────────

    @GetMapping("/sage")
    public ExportSage sage(@RequestParam String mois) {
        return sage.operations(mois);
    }

    @GetMapping("/sage/parametres")
    public ParametresSage parametresSage() {
        return sage.parametres();
    }

    @PutMapping("/sage/parametres")
    public ParametresSage changerParametreSage(@RequestBody ParametreSageRequest req) {
        sage.changerParametre(req);
        return sage.parametres();
    }

    @PostMapping("/sage/export")
    public ResponseEntity<byte[]> exporter(@RequestBody MoisRequest req, @AuthenticationPrincipal User user) {
        SageService.Fichier f = sage.exporter(req == null ? null : req.mois(), user);
        return fichier(f.nom(), "text/csv", f.contenu());
    }

    private static ResponseEntity<byte[]> fichier(String nom, String type, byte[] contenu) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(nom == null ? "piece" : nom, StandardCharsets.UTF_8).build().toString())
                .contentType(MediaType.parseMediaType(type))
                .body(contenu);
    }
}
