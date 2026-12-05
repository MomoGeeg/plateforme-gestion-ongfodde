package ong.fodde.modules.financier.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.financier.dto.SuiviBudgetaireDtos.BudgetProjetLigne;
import ong.fodde.modules.financier.dto.SuiviBudgetaireDtos.FicheBudget;
import ong.fodde.modules.financier.dto.SuiviBudgetaireDtos.ReamenagementRequest;
import ong.fodde.modules.financier.dto.SuiviBudgetaireDtos.ReamenagementResume;
import ong.fodde.modules.financier.dto.SuiviBudgetaireDtos.RenvoiRequest;
import ong.fodde.modules.financier.service.SuiviBudgetaireService;
import ong.fodde.modules.financier.service.SuiviBudgetaireService.FichierAccord;

/** Suivi budgétaire des projets (liste, fiche) et circuit des réaménagements. */
@RestController
@RequestMapping("/api/suivi-budgetaire")
public class SuiviBudgetaireController {

    private static final String LECTURE =
            "hasAnyAuthority('ROLE_RESPONSABLE_PROGRAMMES', 'ROLE_RAF', 'ROLE_SE', 'ROLE_COMPTABLE', 'ROLE_ADMIN')";

    private final SuiviBudgetaireService service;

    public SuiviBudgetaireController(SuiviBudgetaireService service) {
        this.service = service;
    }

    @GetMapping("/projets")
    @PreAuthorize(LECTURE)
    public List<BudgetProjetLigne> lister(@RequestParam(required = false) Integer exercice) {
        return service.lister(exercice);
    }

    @GetMapping("/projets/{projetId}")
    @PreAuthorize(LECTURE)
    public FicheBudget fiche(@PathVariable UUID projetId) {
        return service.fiche(projetId);
    }

    @PostMapping("/projets/{projetId}/reamenagements")
    @PreAuthorize("hasAnyAuthority('ROLE_RESPONSABLE_PROGRAMMES', 'ROLE_ADMIN')")
    public ReamenagementResume proposer(@PathVariable UUID projetId, @RequestBody ReamenagementRequest req,
                                        @AuthenticationPrincipal User user) {
        return service.proposer(projetId, req, user.getId());
    }

    @PatchMapping("/reamenagements/{id}/valider-raf")
    @PreAuthorize("hasAuthority('ROLE_RAF')")
    public ReamenagementResume validerRaf(@PathVariable UUID id, @AuthenticationPrincipal User user) {
        return service.validerRaf(id, user.getId());
    }

    @PatchMapping("/reamenagements/{id}/valider-de")
    @PreAuthorize("hasAuthority('ROLE_SE')")
    public ReamenagementResume validerDe(@PathVariable UUID id, @AuthenticationPrincipal User user) {
        return service.validerDe(id, user.getId());
    }

    @PatchMapping("/reamenagements/{id}/renvoyer")
    @PreAuthorize("hasAnyAuthority('ROLE_RAF', 'ROLE_SE')")
    public ReamenagementResume renvoyer(@PathVariable UUID id, @RequestBody RenvoiRequest req,
                                        @AuthenticationPrincipal User user) {
        return service.renvoyer(id, req == null ? null : req.motif(), user.getId());
    }

    @PostMapping(value = "/reamenagements/{id}/accord-bailleur", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyAuthority('ROLE_RESPONSABLE_PROGRAMMES', 'ROLE_RAF', 'ROLE_SE')")
    public ReamenagementResume deposerAccord(@PathVariable UUID id, @RequestParam MultipartFile fichier) {
        return service.deposerAccordBailleur(id, fichier);
    }

    @GetMapping("/reamenagements/{id}/accord-bailleur")
    @PreAuthorize(LECTURE)
    public ResponseEntity<byte[]> lireAccord(@PathVariable UUID id) {
        FichierAccord f = service.lireAccordBailleur(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(f.nom()).build().toString())
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(f.contenu());
    }
}
