package ong.fodde.modules.rh.controller;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Map;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.rh.dto.PresenceDtos.Apercu;
import ong.fodde.modules.rh.dto.PresenceDtos.Correction;
import ong.fodde.modules.rh.dto.PresenceDtos.Fichier;
import ong.fodde.modules.rh.dto.PresenceDtos.FichePresence;
import ong.fodde.modules.rh.dto.PresenceDtos.ListeJour;
import ong.fodde.modules.rh.dto.PresenceDtos.RecapMois;
import ong.fodde.modules.rh.dto.PresenceDtos.ResultatImport;
import ong.fodde.modules.rh.service.PresencesService;
import ong.fodde.shared.exception.BusinessException;

/**
 * Présences de la RAF. Lecture et import : RAF, RH, admin. Clôture d'un mois : RAF seulement.
 * Les exports Excel et PDF sont produits par le navigateur à partir du récapitulatif.
 */
@RestController
@RequestMapping("/api/rh/presences")
@PreAuthorize("hasAnyAuthority('ROLE_RAF', 'ROLE_RH', 'ROLE_ADMIN')")
public class PresencesController {

    private final PresencesService presences;

    public PresencesController(PresencesService presences) {
        this.presences = presences;
    }

    private static YearMonth mois(String mois, LocalDate aujourdhui) {
        if (mois == null || mois.isBlank()) {
            return YearMonth.from(aujourdhui);
        }
        try {
            return YearMonth.parse(mois.trim());
        } catch (RuntimeException e) {
            throw new BusinessException("Mois invalide (attendu AAAA-MM) : " + mois);
        }
    }

    @GetMapping("/jour")
    public ListeJour jour(@RequestParam(required = false) LocalDate date) {
        LocalDate aujourdhui = LocalDate.now();
        return presences.jour(date == null ? aujourdhui : date, aujourdhui);
    }

    @GetMapping("/absents-du-jour")
    public Map<String, Integer> absentsDuJour() {
        return Map.of("nombre", presences.absentsDuJour(LocalDate.now()));
    }

    @GetMapping("/mois")
    public RecapMois recapitulatif(@RequestParam(required = false) String mois) {
        LocalDate aujourdhui = LocalDate.now();
        return presences.mois(mois(mois, aujourdhui), aujourdhui);
    }

    @GetMapping("/employes/{id}")
    public FichePresence fiche(@PathVariable UUID id, @RequestParam(required = false) String mois) {
        LocalDate aujourdhui = LocalDate.now();
        return presences.fiche(id, mois(mois, aujourdhui), aujourdhui);
    }

    @PostMapping("/clotures/{mois}")
    @PreAuthorize("hasAuthority('ROLE_RAF')")
    public RecapMois cloturer(@PathVariable String mois, @AuthenticationPrincipal User user) {
        LocalDate aujourdhui = LocalDate.now();
        return presences.cloturer(mois(mois, aujourdhui), user, aujourdhui);
    }

    @PostMapping("/import/apercu")
    public Apercu apercu(@Valid @RequestBody Fichier fichier) {
        return presences.apercu(fichier.lignes(), LocalDate.now());
    }

    @PostMapping("/import")
    public ResultatImport importer(@Valid @RequestBody Fichier fichier, @AuthenticationPrincipal User user) {
        return presences.importer(fichier.lignes(), user, LocalDate.now());
    }

    @PutMapping("/pointages")
    public FichePresence corriger(@Valid @RequestBody Correction correction, @AuthenticationPrincipal User user) {
        return presences.corriger(correction, user, LocalDate.now());
    }
}
