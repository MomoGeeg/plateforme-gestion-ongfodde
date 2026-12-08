package ong.fodde.modules.financier.controller;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.financier.service.JustificationAvanceService;
import ong.fodde.modules.financier.service.JustificationAvanceService.Fichier;
import ong.fodde.modules.financier.service.JustificationAvanceService.JustificationResponse;

/** Justificatifs d'avance : dépôt (montant, date, pièces), liste, pièces. Décisions : /api/circuits. */
@RestController
public class JustificationAvanceController {

    private final JustificationAvanceService service;

    public JustificationAvanceController(JustificationAvanceService service) {
        this.service = service;
    }

    @PostMapping(value = "/api/avances/{id}/justifications", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("isAuthenticated()")
    public JustificationResponse soumettre(@PathVariable UUID id, @RequestParam BigDecimal montant,
                                           @RequestParam(required = false) LocalDate date,
                                           @RequestParam(required = false) String commentaire,
                                           @RequestParam(name = "fichiers", required = false) List<MultipartFile> fichiers,
                                           @AuthenticationPrincipal User user) {
        return service.soumettre(id, montant, date, commentaire, fichiers, user);
    }

    @GetMapping("/api/avances/{id}/justifications")
    @PreAuthorize("isAuthenticated()")
    public List<JustificationResponse> lister(@PathVariable UUID id, @AuthenticationPrincipal User user) {
        return service.lister(id, user);
    }

    @GetMapping("/api/justifications/{id}/pieces/{pieceId}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<byte[]> piece(@PathVariable UUID id, @PathVariable UUID pieceId,
                                        @AuthenticationPrincipal User user) {
        Fichier f = service.telecharger(id, pieceId, user);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(f.nom(), StandardCharsets.UTF_8).build().toString())
                .contentType(MediaType.parseMediaType(f.contentType()))
                .body(f.contenu());
    }
}
