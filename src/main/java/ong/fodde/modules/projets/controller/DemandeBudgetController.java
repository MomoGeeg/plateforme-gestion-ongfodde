package ong.fodde.modules.projets.controller;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.projets.dto.DemandeBudgetResponse;
import ong.fodde.modules.projets.dto.RepartitionBudget;
import ong.fodde.modules.projets.service.DemandeBudgetService;

@RestController
public class DemandeBudgetController {

    private final DemandeBudgetService service;

    public DemandeBudgetController(DemandeBudgetService service) {
        this.service = service;
    }

    @PostMapping("/api/projets/{id}/demandes-budget")
    @PreAuthorize("isAuthenticated()")
    public DemandeBudgetResponse demander(@PathVariable UUID id, @RequestBody RepartitionBudget repartition,
                                          @AuthenticationPrincipal User user) {
        return service.demander(id, repartition, user);
    }

    @GetMapping("/api/projets/{id}/demandes-budget")
    @PreAuthorize("isAuthenticated()")
    public List<DemandeBudgetResponse> lister(@PathVariable UUID id) {
        return service.lister(id);
    }

    @PatchMapping("/api/demandes-budget/{id}/valider-raf")
    @PreAuthorize("isAuthenticated()")
    public DemandeBudgetResponse validerRaf(@PathVariable UUID id, @AuthenticationPrincipal User user) {
        return service.validerRaf(id, user);
    }

    @PatchMapping("/api/demandes-budget/{id}/valider-se")
    @PreAuthorize("isAuthenticated()")
    public DemandeBudgetResponse validerSe(@PathVariable UUID id, @AuthenticationPrincipal User user) {
        return service.validerSe(id, user);
    }

    @PatchMapping("/api/demandes-budget/{id}/rejeter")
    @PreAuthorize("isAuthenticated()")
    public DemandeBudgetResponse rejeter(@PathVariable UUID id, @RequestBody Map<String, String> body,
                                         @AuthenticationPrincipal User user) {
        return service.rejeter(id, body.get("motif"), user);
    }
}
