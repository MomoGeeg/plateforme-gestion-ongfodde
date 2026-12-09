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
import ong.fodde.modules.tresorerie.dto.TresorerieDtos.Tresorerie;
import ong.fodde.modules.tresorerie.service.TresorerieService;

/** Page Trésorerie de l'espace RAF. */
@RestController
@RequestMapping("/api/tresorerie")
@PreAuthorize("hasAnyAuthority('ROLE_RAF', 'ROLE_ADMIN')")
public class TresorerieController {

    private final TresorerieService service;

    public TresorerieController(TresorerieService service) {
        this.service = service;
    }

    @GetMapping
    public Tresorerie tresorerie() {
        return service.tresorerie(LocalDate.now());
    }

    @GetMapping("/mouvements")
    public List<Mouvement> mouvements(@RequestParam UUID compteId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate au) {
        return service.mouvements(compteId, du, au);
    }
}
