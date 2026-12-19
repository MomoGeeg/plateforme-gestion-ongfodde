package ong.fodde.modules.circuits.controller;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.circuits.dto.CircuitDtos.DemandeAValiderDetail;
import ong.fodde.modules.circuits.dto.CircuitDtos.MotifRequest;
import ong.fodde.modules.circuits.entity.EtapeDemande;
import ong.fodde.modules.circuits.entity.StatutEtape;
import ong.fodde.modules.circuits.entity.TypeCircuit;
import ong.fodde.modules.circuits.service.CircuitValidationService;
import ong.fodde.modules.circuits.service.CircuitValidationService.DemandeAValider;
import ong.fodde.modules.circuits.service.DecisionCircuit;
import ong.fodde.shared.exception.BusinessException;

/** Circuits de validation : ce qui attend la personne connectée, et ses décisions, d'après le moteur. */
@RestController
@RequestMapping("/api/circuits")
public class CircuitValidationController {

    private final CircuitValidationService service;
    private final Map<TypeCircuit, DecisionCircuit> branches;

    public CircuitValidationController(CircuitValidationService service, List<DecisionCircuit> branches) {
        this.service = service;
        this.branches = branches.stream().collect(Collectors.toMap(DecisionCircuit::type, Function.identity()));
    }

    /** Demandes dont l'étape courante attend un rôle de l'utilisateur ; jamais ses propres demandes. */
    @GetMapping("/a-valider")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<DemandeAValider>> aValider(@AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(service.aValider(currentUser));
    }

    /** Même liste, avec le détail de chaque demande (circuits branchés) et l'étape franchie. */
    @GetMapping("/a-valider/detail")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<DemandeAValiderDetail>> aValiderDetail(@AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(service.aValider(currentUser).stream().map(d -> {
            DecisionCircuit branche = branches.get(d.type());
            if (branche != null && !branche.gere(d.demandeId())) {
                branche = null;
            }
            return new DemandeAValiderDetail(d.type(), d.demandeId(), d.libelleEtape(),
                    etapeFranchie(d.type(), d.demandeId()), branche != null,
                    branche == null ? null : branche.ligne(d.demandeId()).orElse(null));
        }).toList());
    }

    @PostMapping("/{type}/{id}/valider")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Void> valider(@PathVariable TypeCircuit type, @PathVariable UUID id,
                                        @AuthenticationPrincipal User currentUser) {
        branche(type, id).valider(id, currentUser);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{type}/{id}/renvoyer")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Void> renvoyer(@PathVariable TypeCircuit type, @PathVariable UUID id,
                                         @RequestBody(required = false) MotifRequest requete,
                                         @AuthenticationPrincipal User currentUser) {
        branche(type, id).renvoyer(id, requete == null ? null : requete.motif(), currentUser);
        return ResponseEntity.noContent().build();
    }

    private DecisionCircuit branche(TypeCircuit type, UUID id) {
        return Optional.ofNullable(branches.get(type)).filter(b -> b.gere(id)).orElseThrow(() ->
                new BusinessException("Ce circuit n'est pas encore branché sur le moteur de validation"));
    }

    /** Dernière étape validée (« validée par le RP »), ou null. */
    private String etapeFranchie(TypeCircuit type, UUID id) {
        return service.etapes(type, id).stream()
                .filter(e -> e.getStatut() == StatutEtape.VALIDEE)
                .max(Comparator.comparing(EtapeDemande::getOrdre))
                .map(e -> "validée par " + LIBELLES.getOrDefault(e.getRoleValideur(), "le valideur"))
                .orElse(null);
    }

    private static final Map<String, String> LIBELLES = Map.of(
            "ROLE_RESPONSABLE_PROGRAMMES", "le RP",
            "ROLE_RAF", "la RAF",
            "ROLE_SE", "le Directeur exécutif",
            "ROLE_COMPTABLE", "le comptable");
}
