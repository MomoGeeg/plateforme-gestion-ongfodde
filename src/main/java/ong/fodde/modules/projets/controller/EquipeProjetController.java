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

/** Équipe d'un projet constituée par la RH. */
@RestController
@RequestMapping("/api/projets/{projetId}/equipe-employes")
@PreAuthorize("hasAuthority('ROLE_RH') or hasAuthority('ROLE_ADMIN')")
public class EquipeProjetController {

    private final EquipeProjetService service;

    public EquipeProjetController(EquipeProjetService service) {
        this.service = service;
    }

    @GetMapping
    public List<MembreEquipe> lister(@PathVariable UUID projetId) {
        return service.lister(projetId);
    }

    @GetMapping("/candidats")
    public List<CandidatEquipe> candidats(@PathVariable UUID projetId) {
        return service.candidats(projetId);
    }

    @PostMapping
    public ResponseEntity<MembreEquipe> ajouter(@PathVariable UUID projetId,
                                                @Valid @RequestBody AjoutMembre requete) {
        return ResponseEntity.ok(service.ajouter(projetId, requete));
    }

    @DeleteMapping("/{employeId}")
    public ResponseEntity<Void> retirer(@PathVariable UUID projetId, @PathVariable UUID employeId) {
        service.retirer(projetId, employeId);
        return ResponseEntity.noContent().build();
    }
}
