package ong.fodde.modules.tresorerie.controller;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import ong.fodde.modules.tresorerie.dto.TresorerieDtos.Mouvement;
import ong.fodde.modules.tresorerie.dto.TresorerieDtos.PlanTresorerie;
import ong.fodde.modules.tresorerie.dto.TresorerieDtos.Tresorerie;
import ong.fodde.modules.tresorerie.service.PlanTresorerieService;
import ong.fodde.modules.tresorerie.service.TresorerieService;

/** Pages Trésorerie et Plan de trésorerie de l'espace RAF. */
@RestController
@RequestMapping("/api/tresorerie")
@PreAuthorize("hasAnyAuthority('ROLE_RAF', 'ROLE_ADMIN')")
public class TresorerieController {

    private final TresorerieService service;
    private final PlanTresorerieService plan;

    public TresorerieController(TresorerieService service, PlanTresorerieService plan) {
        this.service = service;
        this.plan = plan;
    }

    @GetMapping
    public Tresorerie tresorerie() {
        return service.tresorerie(LocalDate.now());
    }

    @GetMapping("/mouvements")
    public List<Mouvement> mouvements(@RequestParam UUID compteId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate au,
            @RequestParam(required = false) String sens,
            @RequestParam(required = false) String rapprochement) {
        return service.mouvements(compteId, du, au, sens, rapprochement);
    }

    /** vue : MOIS (par défaut) ou SEMAINE. */
    @GetMapping("/plan")
    public PlanTresorerie plan(@RequestParam(defaultValue = PlanTresorerieService.MOIS) String vue) {
        return plan.plan(LocalDate.now(), vue);
    }
}
