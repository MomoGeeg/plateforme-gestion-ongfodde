package ong.fodde.modules.projets.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import ong.fodde.modules.projets.dto.ProgrammeDtos.ProgrammeRequest;
import ong.fodde.modules.projets.dto.ProgrammeDtos.ProgrammeResponse;
import ong.fodde.modules.projets.service.ProgrammeService;

/** Programmes : lecture pour le pilotage, écriture pour le responsable des programmes et l'administrateur. */
@RestController
@RequestMapping("/api/programmes")
public class ProgrammeController {

    private final ProgrammeService programmeService;

    public ProgrammeController(ProgrammeService programmeService) {
        this.programmeService = programmeService;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('ROLE_RESPONSABLE_PROGRAMMES', 'ROLE_CHARGE_PROGRAMME', 'ROLE_SE', 'ROLE_RAF', 'ROLE_ADMIN')")
    public List<ProgrammeResponse> lister() {
        return programmeService.lister();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ROLE_RESPONSABLE_PROGRAMMES', 'ROLE_CHARGE_PROGRAMME', 'ROLE_SE', 'ROLE_RAF', 'ROLE_ADMIN')")
    public ProgrammeResponse lire(@PathVariable UUID id) {
        return programmeService.lire(id);
    }

    @PostMapping
    @PreAuthorize("hasAnyAuthority('ROLE_RESPONSABLE_PROGRAMMES', 'ROLE_ADMIN')")
    public ResponseEntity<ProgrammeResponse> creer(@Valid @RequestBody ProgrammeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(programmeService.creer(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ROLE_RESPONSABLE_PROGRAMMES', 'ROLE_ADMIN')")
    public ProgrammeResponse modifier(@PathVariable UUID id, @Valid @RequestBody ProgrammeRequest request) {
        return programmeService.modifier(id, request);
    }
}
