package ong.fodde.modules.circuits.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.circuits.service.CircuitValidationService;
import ong.fodde.modules.circuits.service.CircuitValidationService.DemandeAValider;

/** Circuits de validation : ce qui attend la personne connectée, d'après le moteur. */
@RestController
@RequestMapping("/api/circuits")
public class CircuitValidationController {

    private final CircuitValidationService service;

    public CircuitValidationController(CircuitValidationService service) {
        this.service = service;
    }

    /** Demandes dont l'étape courante attend un rôle de l'utilisateur ; jamais ses propres demandes. */
    @GetMapping("/a-valider")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<DemandeAValider>> aValider(@AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(service.aValider(currentUser));
    }
}
