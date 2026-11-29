package ong.fodde.modules.acquisitions.controller;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.acquisitions.dto.AcquisitionRequest;
import ong.fodde.modules.acquisitions.dto.AcquisitionResponse;
import ong.fodde.modules.acquisitions.dto.BonCommandeRequest;
import ong.fodde.modules.acquisitions.service.AcquisitionService;
import ong.fodde.modules.historique.dto.EtapeHistorique;

@RestController
@RequestMapping("/api/acquisitions")
public class AcquisitionController {

    private final AcquisitionService acquisitionService;

    public AcquisitionController(AcquisitionService acquisitionService) {
        this.acquisitionService = acquisitionService;
    }

    /** Toutes les acquisitions ; la logistique en a besoin pour inventorier celles qui sont conformes. */
    @GetMapping
    @PreAuthorize("hasAuthority('ROLE_RAF') or hasAuthority('ROLE_SE') or hasAuthority('ROLE_ADMIN') or hasAuthority('ROLE_RESPONSABLE_LOGISTIQUE') or hasAuthority('ROLE_RESPONSABLE_PROGRAMMES') or hasAuthority('ROLE_COMPTABLE')")
    public ResponseEntity<List<AcquisitionResponse>> listerToutesAcquisitions() {
        return ResponseEntity.ok(acquisitionService.listerToutesAcquisitions());
    }

    /** Acquisitions demandées par l'utilisateur connecté. */
    @GetMapping("/mes-acquisitions")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<AcquisitionResponse>> mesAcquisitions(@AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(acquisitionService.mesAcquisitions(currentUser.getId()));
    }

    /** Historique des validations : qui a fait quoi, quand, avec quel motif. */
    @GetMapping("/{id}/historique")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<EtapeHistorique>> historique(@PathVariable UUID id,
                                                            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(acquisitionService.historique(id, currentUser));
    }

    /** Tout utilisateur peut demander une acquisition. */
    @PostMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<AcquisitionResponse> creerAcquisition(
            @Valid @RequestBody AcquisitionRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                acquisitionService.creerAcquisition(request, currentUser));
    }

    @PatchMapping("/{id}/valider-rp")
    @PreAuthorize("hasAuthority('ROLE_RESPONSABLE_PROGRAMMES')")
    public ResponseEntity<AcquisitionResponse> validerParRp(@PathVariable UUID id,
                                                            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(acquisitionService.validerParRp(id, currentUser.getId()));
    }

    @PatchMapping("/{id}/valider-raf")
    @PreAuthorize("hasAuthority('ROLE_RAF')")
    public ResponseEntity<AcquisitionResponse> validerParRaf(@PathVariable UUID id,
                                                             @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(acquisitionService.validerParRaf(id, currentUser.getId()));
    }

    @PatchMapping("/{id}/rejeter")
    @PreAuthorize("hasAuthority('ROLE_RAF') or hasAuthority('ROLE_RESPONSABLE_PROGRAMMES')")
    public ResponseEntity<AcquisitionResponse> rejeter(@PathVariable UUID id,
                                                       @RequestBody Map<String, String> body,
                                                       @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(acquisitionService.rejeter(id, body.get("motif"), currentUser.getId()));
    }

    @PostMapping("/{id}/bon-commande")
    @PreAuthorize("hasAuthority('ROLE_COMPTABLE')")
    public ResponseEntity<AcquisitionResponse> etablirBonCommande(@PathVariable UUID id,
                                                                  @Valid @RequestBody BonCommandeRequest request,
                                                                  @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(acquisitionService.etablirBonCommande(id, request, currentUser.getId()));
    }

    @PatchMapping("/{id}/conforme-raf")
    @PreAuthorize("hasAuthority('ROLE_RAF')")
    public ResponseEntity<AcquisitionResponse> conformeParRaf(@PathVariable UUID id,
                                                              @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(acquisitionService.conformeParRaf(id, currentUser.getId()));
    }

    @PatchMapping("/{id}/conforme-de")
    @PreAuthorize("hasAuthority('ROLE_SE')")
    public ResponseEntity<AcquisitionResponse> conformeParDe(@PathVariable UUID id,
                                                             @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(acquisitionService.conformeParDe(id, currentUser.getId()));
    }

    @PatchMapping("/{id}/rejeter-bon")
    @PreAuthorize("hasAuthority('ROLE_RAF') or hasAuthority('ROLE_SE')")
    public ResponseEntity<AcquisitionResponse> rejeterBon(@PathVariable UUID id,
                                                          @RequestBody Map<String, String> body,
                                                          @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(acquisitionService.rejeterBon(id, body.get("motif"), currentUser.getId()));
    }
}
