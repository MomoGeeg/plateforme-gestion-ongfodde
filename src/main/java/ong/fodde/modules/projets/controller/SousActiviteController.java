package ong.fodde.modules.projets.controller;

import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.projets.dto.SousActiviteDtos.DecisionRequest;
import ong.fodde.modules.projets.dto.SousActiviteDtos.FicheSousActivite;
import ong.fodde.modules.projets.dto.SousActiviteDtos.ListeSousActivites;
import ong.fodde.modules.projets.service.SousActiviteService;

/** Sous-activités programmées par le terrain : liste, fiche et circuit de validation (RP puis RAF). */
@RestController
@RequestMapping("/api/sous-activites")
public class SousActiviteController {

    private final SousActiviteService service;

    public SousActiviteController(SousActiviteService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('ROLE_RESPONSABLE_PROGRAMMES', 'ROLE_RAF', 'ROLE_SE')")
    public ListeSousActivites lister(@RequestParam(required = false) String onglet,
                                     @RequestParam(required = false) UUID projetId,
                                     @RequestParam(required = false) String q,
                                     @RequestParam(required = false) String mois) {
        return service.lister(onglet, projetId, q, mois);
    }

    /** Lue aussi par le comptable : pièce d'un appel de fonds. */
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ROLE_RESPONSABLE_PROGRAMMES', 'ROLE_RAF', 'ROLE_SE', 'ROLE_COMPTABLE')")
    public FicheSousActivite fiche(@PathVariable UUID id) {
        return service.fiche(id);
    }

    @PatchMapping("/{id}/valider-rp")
    @PreAuthorize("hasAuthority('ROLE_RESPONSABLE_PROGRAMMES')")
    public FicheSousActivite validerRp(@PathVariable UUID id, @AuthenticationPrincipal User user) {
        return service.validerRp(id, user);
    }

    @PatchMapping("/{id}/valider-raf")
    @PreAuthorize("hasAuthority('ROLE_RAF')")
    public FicheSousActivite validerRaf(@PathVariable UUID id, @AuthenticationPrincipal User user) {
        return service.validerRaf(id, user);
    }

    /** Déblocage des fonds : crée l'avance de la sous-activité validée. */
    @PatchMapping("/{id}/debloquer-fonds")
    @PreAuthorize("hasAnyAuthority('ROLE_COMPTABLE', 'ROLE_RAF', 'ROLE_ADMIN')")
    public java.util.Map<String, UUID> debloquerFonds(@PathVariable UUID id, @AuthenticationPrincipal User user) {
        return java.util.Map.of("avanceId", service.debloquerFonds(id, user));
    }

    @PatchMapping("/{id}/renvoyer")
    @PreAuthorize("hasAnyAuthority('ROLE_RESPONSABLE_PROGRAMMES', 'ROLE_RAF')")
    public FicheSousActivite renvoyer(@PathVariable UUID id, @RequestBody DecisionRequest requete,
                                      @AuthenticationPrincipal User user) {
        return service.renvoyer(id, requete == null ? null : requete.commentaire(), user);
    }
}
