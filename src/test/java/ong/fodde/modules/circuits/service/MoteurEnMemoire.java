package ong.fodde.modules.circuits.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import ong.fodde.modules.circuits.entity.CircuitValidation;
import ong.fodde.modules.circuits.entity.EtapeDemande;
import ong.fodde.modules.circuits.entity.TypeCircuit;
import ong.fodde.modules.circuits.repository.CircuitValidationRepository;
import ong.fodde.modules.circuits.repository.EtapeDemandeRepository;

/** Moteur des circuits sur des listes en mémoire, avec les circuits par défaut du 07/12/2026. */
public final class MoteurEnMemoire {

    public final List<CircuitValidation> config = new ArrayList<>();
    public final List<EtapeDemande> base = new ArrayList<>();
    public final CircuitValidationService service;

    public MoteurEnMemoire() {
        CircuitValidationRepository circuits = mock(CircuitValidationRepository.class);
        EtapeDemandeRepository etapes = mock(EtapeDemandeRepository.class);
        when(circuits.findByActifTrueAndIsDeletedFalse()).thenAnswer(i -> config.stream().filter(CircuitValidation::isActif).toList());
        when(etapes.findByTypeDemandeAndDemandeId(any(), any())).thenAnswer(i -> base.stream()
                .filter(e -> e.getTypeDemande() == i.getArgument(0) && e.getDemandeId().equals(i.getArgument(1)))
                .collect(Collectors.toCollection(ArrayList::new)));
        when(etapes.findByStatutAndRoleValideurIn(any(), anyCollection())).thenAnswer(i -> {
            Collection<String> roles = i.getArgument(1);
            return base.stream().filter(e -> e.getStatut() == i.getArgument(0) && roles.contains(e.getRoleValideur())).toList();
        });
        when(etapes.save(any(EtapeDemande.class))).thenAnswer(i -> garder(i.getArgument(0)));
        when(etapes.saveAll(any())).thenAnswer(i -> {
            Iterable<EtapeDemande> l = i.getArgument(0);
            l.forEach(this::garder);
            return l;
        });
        service = new CircuitValidationService(circuits, etapes);
        etape(TypeCircuit.SOUS_ACTIVITE, 1, "ROLE_RESPONSABLE_PROGRAMMES", "Validation du responsable des programmes");
        etape(TypeCircuit.SOUS_ACTIVITE, 2, "ROLE_RAF", "Validation du RAF");
        etape(TypeCircuit.TOUS, 1, "ROLE_SE", "Validation du Directeur exécutif").setRepli(true);
    }

    public CircuitValidation etape(TypeCircuit type, int ordre, String role, String libelle) {
        CircuitValidation c = new CircuitValidation();
        c.setTypeDemande(type);
        c.setPhase("DEMANDE");
        c.setOrdre(ordre);
        c.setRoleValideur(role);
        c.setLibelle(libelle);
        config.add(c);
        return c;
    }

    private EtapeDemande garder(EtapeDemande e) {
        if (e.getId() == null) {
            e.setId(UUID.randomUUID());
        }
        if (base.stream().noneMatch(x -> x == e)) {
            base.add(e);
        }
        return e;
    }
}
