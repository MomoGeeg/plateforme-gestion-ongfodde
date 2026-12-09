package ong.fodde.modules.rh.controller;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.rh.dto.RhRafDtos.Affectables;
import ong.fodde.modules.rh.dto.RhRafDtos.AffectationRequete;
import ong.fodde.modules.rh.dto.RhRafDtos.CongesTableau;
import ong.fodde.modules.rh.dto.RhRafDtos.EmployesTableau;
import ong.fodde.modules.rh.dto.RhRafDtos.EquipeDetail;
import ong.fodde.modules.rh.dto.RhRafDtos.EvaluationsTableau;
import ong.fodde.modules.rh.dto.RhRafDtos.GroupeProgramme;
import ong.fodde.modules.rh.dto.RhRafDtos.NouvelleCampagne;
import ong.fodde.modules.rh.dto.RhRafDtos.Planification;
import ong.fodde.modules.rh.dto.RhRafDtos.Realisation;
import ong.fodde.modules.rh.service.RhCongesService;
import ong.fodde.modules.rh.service.RhEmployesService;
import ong.fodde.modules.rh.service.RhEquipesService;
import ong.fodde.modules.rh.service.RhEvaluationsService;

/**
 * Pages Ressources humaines de la RAF : Employés, Équipes projets, Congés, Évaluations.
 * Les décisions sur les congés passent par le moteur (/api/circuits/CONGE/{id}/valider|renvoyer)
 * ou par /api/conges/{id}/approuver|rejeter.
 */
@RestController
@RequestMapping("/api/rh")
@PreAuthorize("hasAnyAuthority('ROLE_RAF', 'ROLE_RH', 'ROLE_ADMIN')")
public class RhRafController {

    private final RhEmployesService employes;
    private final RhEquipesService equipes;
    private final RhCongesService conges;
    private final RhEvaluationsService evaluations;

    public RhRafController(RhEmployesService employes, RhEquipesService equipes, RhCongesService conges,
                           RhEvaluationsService evaluations) {
        this.employes = employes;
        this.equipes = equipes;
        this.conges = conges;
        this.evaluations = evaluations;
    }

    @GetMapping("/employes/tableau")
    public EmployesTableau employes() {
        return employes.tableau(LocalDate.now());
    }

    // ── Équipes projets ──────────────────────────────────────────────────

    @GetMapping("/equipes")
    public List<GroupeProgramme> projets() {
        return equipes.projets();
    }

    @GetMapping("/equipes/affectables")
    public Affectables affectables() {
        return equipes.affectables();
    }

    @GetMapping("/equipes/{projetId}")
    public EquipeDetail equipe(@PathVariable UUID projetId) {
        return equipes.equipe(projetId, LocalDate.now());
    }

    @PostMapping("/equipes/{projetId}/affectations")
    public ResponseEntity<Map<String, UUID>> affecter(@PathVariable UUID projetId,
                                                      @Valid @RequestBody AffectationRequete requete) {
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("id", equipes.affecter(projetId, requete)));
    }

    @PutMapping("/affectations/{id}")
    public ResponseEntity<Void> modifier(@PathVariable UUID id, @Valid @RequestBody AffectationRequete requete) {
        equipes.modifier(id, requete);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/affectations/{id}")
    public ResponseEntity<Void> retirer(@PathVariable UUID id) {
        equipes.retirer(id);
        return ResponseEntity.noContent().build();
    }

    // ── Congés ───────────────────────────────────────────────────────────

    /** mois : AAAA-MM, mois en cours par défaut. */
    @GetMapping("/conges/tableau")
    public CongesTableau conges(@RequestParam(required = false) String mois, @AuthenticationPrincipal User user) {
        return conges.tableau(LocalDate.now(), mois == null || mois.isBlank() ? null : YearMonth.parse(mois), user);
    }

    @GetMapping("/conges/jours-ouvres")
    public Map<String, Integer> joursOuvres(@RequestParam LocalDate debut, @RequestParam LocalDate fin) {
        return Map.of("jours", fin.isBefore(debut) ? 0 : conges.joursOuvres(debut, fin));
    }

    // ── Évaluations ──────────────────────────────────────────────────────

    @GetMapping("/evaluations")
    public EvaluationsTableau evaluations(@RequestParam(required = false) Integer annee) {
        return evaluations.tableau(LocalDate.now(), annee);
    }

    @PostMapping("/evaluations/campagnes")
    public ResponseEntity<Map<String, UUID>> nouvelleCampagne(@Valid @RequestBody NouvelleCampagne requete,
                                                              @AuthenticationPrincipal User user) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of("id", evaluations.nouvelleCampagne(requete, user.getId())));
    }

    @PatchMapping("/evaluations/{id}/planifier")
    public ResponseEntity<Void> planifier(@PathVariable UUID id, @Valid @RequestBody Planification requete) {
        evaluations.planifier(id, requete);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/evaluations/{id}/realiser")
    public ResponseEntity<Void> realiser(@PathVariable UUID id, @Valid @RequestBody Realisation requete) {
        evaluations.realiser(id, requete, LocalDate.now());
        return ResponseEntity.noContent().build();
    }
}
