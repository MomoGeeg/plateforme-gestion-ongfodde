package ong.fodde.modules.projets.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import ong.fodde.modules.projets.dto.ProgrammeDtos.ProgrammeRequest;
import ong.fodde.modules.projets.dto.ProgrammeDtos.ProgrammeResponse;
import ong.fodde.modules.projets.dto.ProgrammePilotageDtos.PilotageResponse;
import ong.fodde.modules.projets.service.ProgrammePilotageService;
import ong.fodde.modules.projets.service.ProgrammeService;

/** Programmes : lecture pour le pilotage, écriture pour le responsable des programmes*/
@RestController
@RequestMapping("/api/programmes")
public class ProgrammeController {

    private final ProgrammeService programmeService;
    private final ProgrammePilotageService pilotageService;

    public ProgrammeController(ProgrammeService programmeService, ProgrammePilotageService pilotageService) {
        this.pilotageService = pilotageService;
        this.programmeService = programmeService;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('ROLE_RESPONSABLE_PROGRAMMES', 'ROLE_CHARGE_PROGRAMME', 'ROLE_SE', 'ROLE_RAF')")
    public List<ProgrammeResponse> lister() {
        return programmeService.lister();
    }

    /** Code que recevra le prochain programme de l'année (lecture seule dans le formulaire). */
    @GetMapping("/prochain-code")
    @PreAuthorize("hasAnyAuthority('ROLE_RESPONSABLE_PROGRAMMES', 'ROLE_CHARGE_PROGRAMME', 'ROLE_SE', 'ROLE_RAF')")
    public java.util.Map<String, String> prochainCode(@org.springframework.web.bind.annotation.RequestParam int annee) {
        return java.util.Map.of("code", programmeService.prochainCode(annee));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ROLE_RESPONSABLE_PROGRAMMES', 'ROLE_CHARGE_PROGRAMME', 'ROLE_SE', 'ROLE_RAF')")
    public ProgrammeResponse lire(@PathVariable UUID id) {
        return programmeService.lire(id);
    }

    @GetMapping("/{id}/pilotage")
    @PreAuthorize("hasAnyAuthority('ROLE_RESPONSABLE_PROGRAMMES', 'ROLE_CHARGE_PROGRAMME', 'ROLE_SE', 'ROLE_RAF')")
    public PilotageResponse pilotage(@PathVariable UUID id) {
        return pilotageService.pilotage(id);
    }

    @PostMapping
    @PreAuthorize("hasAnyAuthority('ROLE_RESPONSABLE_PROGRAMMES')")
    public ResponseEntity<ProgrammeResponse> creer(@Valid @RequestBody ProgrammeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(programmeService.creer(request));
    }

    /** Rattache un projet à ce programme. Réservé au responsable des programmes. */
    @PutMapping("/{id}/projets/{projetId}")
    @PreAuthorize("hasAnyAuthority('ROLE_RESPONSABLE_PROGRAMMES')")
    public ProgrammeResponse rattacher(@PathVariable UUID id, @PathVariable UUID projetId) {
        return programmeService.rattacher(id, projetId);
    }

    /** Retire un projet de ce programme. Réservé au responsable des programmes. */
    @DeleteMapping("/{id}/projets/{projetId}")
    @PreAuthorize("hasAnyAuthority('ROLE_RESPONSABLE_PROGRAMMES')")
    public ProgrammeResponse detacher(@PathVariable UUID id, @PathVariable UUID projetId) {
        return programmeService.detacher(id, projetId);
    }

    /** Soumission au Directeur exécutif : réservée au responsable des programmes. */
    @PatchMapping("/{id}/soumettre")
    @PreAuthorize("hasAnyAuthority('ROLE_RESPONSABLE_PROGRAMMES')")
    public ProgrammeResponse soumettre(@PathVariable UUID id) {
        return programmeService.soumettre(id);
    }

    /** Validation par le RAF. */
    @PatchMapping("/{id}/valider-raf")
    @PreAuthorize("hasAnyAuthority('ROLE_RAF')")
    public ProgrammeResponse validerRaf(@PathVariable UUID id) {
        return programmeService.validerRaf(id);
    }

    /** Validation par le Directeur exécutif (ROLE_SE). */
    @PatchMapping("/{id}/valider-se")
    @PreAuthorize("hasAnyAuthority('ROLE_SE')")
    public ProgrammeResponse validerSe(@PathVariable UUID id) {
        return programmeService.validerSe(id);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ROLE_RESPONSABLE_PROGRAMMES')")
    public ProgrammeResponse modifier(@PathVariable UUID id, @Valid @RequestBody ProgrammeRequest request) {
        return programmeService.modifier(id, request);
    }
}
