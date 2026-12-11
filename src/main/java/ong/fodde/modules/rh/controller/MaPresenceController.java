package ong.fodde.modules.rh.controller;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.rh.dto.PresenceDtos.FichePresence;
import ong.fodde.modules.rh.service.JustificatifsPresenceService;
import ong.fodde.modules.rh.service.JustificatifsPresenceService.Depose;
import ong.fodde.modules.rh.service.JustificatifsPresenceService.Detail;
import ong.fodde.modules.rh.service.JustificatifsPresenceService.Document;
import ong.fodde.modules.rh.service.PresencesService;
import ong.fodde.shared.exception.BusinessException;

/**
 * Présence de la personne connectée (Ma présence) et ses justificatifs. Validation : moteur des
 * circuits (POST /api/circuits/PRESENCE/{id}/valider ou /renvoyer).
 */
@RestController
@RequestMapping("/api/presences")
@PreAuthorize("isAuthenticated()")
public class MaPresenceController {

    private final PresencesService presences;
    private final JustificatifsPresenceService justificatifs;

    public MaPresenceController(PresencesService presences, JustificatifsPresenceService justificatifs) {
        this.presences = presences;
        this.justificatifs = justificatifs;
    }

    @GetMapping("/moi")
    public FichePresence maFiche(@RequestParam(required = false) String mois, @AuthenticationPrincipal User user) {
        LocalDate aujourdhui = LocalDate.now();
        YearMonth m;
        try {
            m = mois == null || mois.isBlank() ? YearMonth.from(aujourdhui) : YearMonth.parse(mois.trim());
        } catch (RuntimeException e) {
            throw new BusinessException("Mois invalide (attendu AAAA-MM) : " + mois);
        }
        return presences.maFiche(user, m, aujourdhui);
    }

    @PostMapping(value = "/justificatifs", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Depose deposer(@RequestParam LocalDate date, @RequestParam String texte,
                          @RequestPart(name = "fichier", required = false) MultipartFile fichier,
                          @AuthenticationPrincipal User user) {
        return justificatifs.deposer(user, date, texte, fichier, LocalDate.now());
    }

    @GetMapping("/justificatifs/{id}")
    public Detail detail(@PathVariable UUID id, @AuthenticationPrincipal User user) {
        return justificatifs.detail(id, user);
    }

    @GetMapping("/justificatifs/{id}/document")
    public ResponseEntity<byte[]> document(@PathVariable UUID id, @AuthenticationPrincipal User user) {
        Document d = justificatifs.document(id, user);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(d.nom(), StandardCharsets.UTF_8).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .contentType(MediaType.parseMediaType(d.contentType()))
                .body(d.contenu());
    }
}
