package ong.fodde.modules.projets.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import ong.fodde.modules.projets.dto.EquipeProjetDtos.AjoutMembre;
import ong.fodde.modules.projets.dto.EquipeProjetDtos.CandidatEquipe;
import ong.fodde.modules.projets.dto.EquipeProjetDtos.MembreEquipe;
import ong.fodde.modules.projets.service.EquipeProjetService;

/** Équipe d'un projet : constituée par la RH seule, lisible par les responsables du projet. */
@RestController
@RequestMapping("/api/projets/{projetId}/equipe-employes")
public class EquipeProjetController {

    private final EquipeProjetService service;

    public EquipeProjetController(EquipeProjetService service) {
        this.service = service;
    }

    /** Lecture : la RH, les responsables du projet et le suivi voient l'équipe avec les postes. */
    @GetMapping
    @PreAuthorize("hasAnyAuthority('ROLE_RH', 'ROLE_RESPONSABLE_PROGRAMMES', 'ROLE_CHARGE_PROGRAMME', 'ROLE_SE', 'ROLE_RAF')")
    public List<MembreEquipe> lister(@PathVariable UUID projetId) {
        return service.lister(projetId);
    }

    @GetMapping("/candidats")
    @PreAuthorize("hasAnyAuthority('ROLE_RH', 'ROLE_RAF')")
    public List<CandidatEquipe> candidats(@PathVariable UUID projetId) {
        return service.candidats(projetId);
    }

    @PostMapping
    @PreAuthorize("hasAnyAuthority('ROLE_RH', 'ROLE_RAF')")
    public ResponseEntity<MembreEquipe> ajouter(@PathVariable UUID projetId,
                                                @Valid @RequestBody AjoutMembre requete) {
        return ResponseEntity.ok(service.ajouter(projetId, requete));
    }

    @DeleteMapping("/{employeId}")
    @PreAuthorize("hasAnyAuthority('ROLE_RH', 'ROLE_RAF')")
    public ResponseEntity<Void> retirer(@PathVariable UUID projetId, @PathVariable UUID employeId) {
        service.retirer(projetId, employeId);
        return ResponseEntity.noContent().build();
    }
}
