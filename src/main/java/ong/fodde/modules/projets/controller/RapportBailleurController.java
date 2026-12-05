package ong.fodde.modules.projets.controller;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import ong.fodde.modules.projets.service.RapportBailleurService;
import ong.fodde.modules.projets.service.RapportBailleurService.FichierRapport;
import ong.fodde.modules.projets.service.RapportBailleurService.RapportBailleurResponse;

/** Rapports aux bailleurs : liste, dépôt par le responsable des programmes, téléchargement. */
@RestController
@RequestMapping("/api/rapports-bailleurs")
public class RapportBailleurController {

    private final RapportBailleurService service;

    public RapportBailleurController(RapportBailleurService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('ROLE_RESPONSABLE_PROGRAMMES', 'ROLE_RAF', 'ROLE_SE')")
    public List<RapportBailleurResponse> lister(@RequestParam(required = false) UUID bailleurId,
                                                @RequestParam(required = false) Integer annee) {
        return service.lister(bailleurId, annee);
    }

    @PostMapping(value = "/{id}/depot", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyAuthority('ROLE_RESPONSABLE_PROGRAMMES', 'ROLE_SE')")
    public RapportBailleurResponse deposer(@PathVariable UUID id,
                                           @RequestParam String statut,
                                           @RequestParam(required = false) String typeRapport,
                                           @RequestParam(required = false) UUID conventionId,
                                           @RequestParam(required = false) List<UUID> projetIds,
                                           @RequestParam(required = false) LocalDate periodeDebut,
                                           @RequestParam(required = false) LocalDate periodeFin,
                                           @RequestParam(required = false) LocalDate dateEnvoi,
                                           @RequestParam(required = false) String commentaire,
                                           @RequestParam(required = false) MultipartFile fichier,
                                           @RequestParam(required = false, name = "annexes") List<MultipartFile> annexes) {
        return service.deposer(id, statut, typeRapport, conventionId, projetIds, periodeDebut, periodeFin,
                dateEnvoi, commentaire, fichier, annexes);
    }

    @GetMapping("/{id}/fichier")
    @PreAuthorize("hasAnyAuthority('ROLE_RESPONSABLE_PROGRAMMES', 'ROLE_RAF', 'ROLE_SE')")
    public ResponseEntity<byte[]> telecharger(@PathVariable UUID id) {
        FichierRapport f = service.telechargerFichier(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(f.nom()).build().toString())
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(f.contenu());
    }
}
