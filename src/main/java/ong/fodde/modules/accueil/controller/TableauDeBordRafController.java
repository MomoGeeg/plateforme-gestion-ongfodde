package ong.fodde.modules.accueil.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import ong.fodde.modules.accueil.dto.TableauDeBordRafDtos.TableauDeBordRaf;
import ong.fodde.modules.accueil.service.TableauDeBordRafService;

/** Tableau de bord de l'espace RAF. */
@RestController
@RequestMapping("/api/tableau-de-bord")
public class TableauDeBordRafController {

    private final TableauDeBordRafService service;

    public TableauDeBordRafController(TableauDeBordRafService service) {
        this.service = service;
    }

    @GetMapping("/raf")
    @PreAuthorize("hasAnyAuthority('ROLE_RAF', 'ROLE_SE', 'ROLE_ADMIN')")
    public TableauDeBordRaf raf(@RequestParam(required = false) Integer annee) {
        return service.tableau(annee);
    }
}
