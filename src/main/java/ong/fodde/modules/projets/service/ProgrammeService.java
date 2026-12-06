package ong.fodde.modules.projets.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ong.fodde.modules.projets.dto.ProgrammeDtos.FinancementResponse;
import ong.fodde.modules.projets.dto.ProgrammeDtos.ProgrammeRequest;
import ong.fodde.modules.projets.dto.ProgrammeDtos.ProgrammeResponse;
import ong.fodde.modules.projets.entity.Programme;
import ong.fodde.modules.projets.entity.StatutProgramme;
import ong.fodde.modules.projets.entity.ProgrammeObjectif;
import ong.fodde.modules.projets.entity.Projet;
import ong.fodde.modules.projets.repository.BailleurRepository;
import ong.fodde.modules.projets.repository.ProgrammeRepository;
import ong.fodde.modules.projets.repository.ProjetRepository;
import ong.fodde.shared.exception.BusinessException;
import ong.fodde.shared.exception.ResourceNotFoundException;

@Service
public class ProgrammeService {

    private final ProgrammeRepository programmeRepository;
    private final ProjetRepository projetRepository;
    private final BailleurRepository bailleurRepository;

    public ProgrammeService(ProgrammeRepository programmeRepository, ProjetRepository projetRepository,
                            BailleurRepository bailleurRepository) {
        this.programmeRepository = programmeRepository;
        this.projetRepository = projetRepository;
        this.bailleurRepository = bailleurRepository;
    }

    @Transactional
    public List<ProgrammeResponse> lister() {
        return programmeRepository.findAll().stream().map(this::cloturerSiTermine).map(this::toResponse).toList();
    }

    @Transactional
    public ProgrammeResponse lire(UUID id) {
        return toResponse(cloturerSiTermine(trouver(id)));
    }

    /** Un programme en cours dont la date de fin est passée passe clôturé. */
    private Programme cloturerSiTermine(Programme p) {
        if (p.getStatut() == StatutProgramme.EN_COURS && p.getDateFin() != null && p.getDateFin().isBefore(LocalDate.now())) {
            p.setStatut(StatutProgramme.CLOTURE);
            return programmeRepository.save(p);
        }
        return p;
    }

    /** Création : code PRG-AAAA-NNN attribué par le système, statut brouillon. */
    @Transactional
    public ProgrammeResponse creer(ProgrammeRequest request) {
        Programme programme = new Programme();
        programme.setCode(prochainCode(request.dateDebut().getYear()));
        programme.setStatut(StatutProgramme.BROUILLON);
        appliquer(programme, request);
        changerStatut(programme, request.statut());
        return toResponse(programmeRepository.save(programme));
    }

    /** Le code suit la forme des projets : PRG-AAAA-NNN, premier numéro libre de l'année. */
    public String prochainCode(int annee) {
        String prefixe = "PRG-" + annee + "-";
        int n = 1;
        while (programmeRepository.existsByCode(prefixe + String.format("%03d", n))) {
            n++;
        }
        return prefixe + String.format("%03d", n);
    }

    /** Le responsable des programmes soumet la fiche au Directeur exécutif. */
    @Transactional
    public ProgrammeResponse soumettre(UUID id) {
        Programme programme = trouver(id);
        if (programme.getStatut() != StatutProgramme.BROUILLON) {
            throw new BusinessException("Seul un programme en brouillon peut être soumis");
        }
        programme.setStatut(StatutProgramme.EN_VALIDATION);
        return toResponse(programmeRepository.save(programme));
    }

    /** Validation du RAF. Le programme passe en cours quand le RAF et le Directeur exécutif ont validé. */
    @Transactional
    public ProgrammeResponse validerRaf(UUID id) {
        return valider(id, true);
    }

    /** Validation du Directeur exécutif. Le programme passe en cours quand le RAF et lui ont validé. */
    @Transactional
    public ProgrammeResponse validerSe(UUID id) {
        return valider(id, false);
    }

    private ProgrammeResponse valider(UUID id, boolean parLeRaf) {
        Programme programme = trouver(id);
        if (programme.getStatut() != StatutProgramme.EN_VALIDATION) {
            throw new BusinessException("Seul un programme soumis peut être validé");
        }
        if (parLeRaf) {
            programme.setValideRaf(true);
        } else {
            programme.setValideSe(true);
        }
        if (programme.isValideRaf() && programme.isValideSe()) {
            programme.setStatut(StatutProgramme.EN_COURS);
        }
        return toResponse(programmeRepository.save(programme));
    }

    @Transactional
    public ProgrammeResponse modifier(UUID id, ProgrammeRequest request) {
        Programme programme = trouver(id);
        if (programme.getStatut() == StatutProgramme.CLOTURE) {
            throw new BusinessException("Un programme clôturé ne se modifie plus");
        }
        boolean enCours = programme.getStatut() == StatutProgramme.EN_COURS;
        boolean changementDeStatut = request.statut() != null && request.statut() != programme.getStatut();
        appliquer(programme, request);
        if (changementDeStatut) {
            changerStatut(programme, request.statut());
            return toResponse(programmeRepository.save(programme));
        }
        // Une modification d un programme en cours doit être validée à nouveau par le RAF et le Directeur exécutif.
        if (enCours) {
            programme.setStatut(StatutProgramme.EN_VALIDATION);
            programme.setValideRaf(false);
            programme.setValideSe(false);
        }
        return toResponse(programmeRepository.save(programme));
    }

    /** Rattache un projet au programme (un projet n'appartient qu'à un programme : il est déplacé s'il l'était). */
    @Transactional
    public ProgrammeResponse rattacher(UUID programmeId, UUID projetId) {
        Programme programme = trouver(programmeId);
        Projet projet = trouverProjet(projetId);
        projet.setProgrammeId(programme.getId());
        projetRepository.save(projet);
        return toResponse(programme);
    }

    /** Un projet appartient toujours à un programme : on change son programme, on ne l'en retire pas. */
    @Transactional
    public ProgrammeResponse detacher(UUID programmeId, UUID projetId) {
        throw new BusinessException("Un projet appartient toujours à un programme : choisissez son nouveau programme dans sa fiche");
    }

    /**
     * Statut choisi dans « Pilotage ». En préparation (brouillon) tant que le programme n'est pas soumis ;
     * en cours seulement après les validations du RAF et du Directeur exécutif ; suspendu depuis en cours ;
     * clôturé depuis en cours ou suspendu.
     */
    void changerStatut(Programme programme, StatutProgramme demande) {
        StatutProgramme actuel = programme.getStatut();
        if (demande == null || demande == actuel) {
            return;
        }
        boolean permis = switch (demande) {
            case BROUILLON -> actuel == StatutProgramme.BROUILLON;
            case EN_VALIDATION -> false;
            case EN_COURS -> programme.isValideRaf() && programme.isValideSe()
                    && (actuel == StatutProgramme.SUSPENDU || actuel == StatutProgramme.EN_VALIDATION);
            case SUSPENDU -> actuel == StatutProgramme.EN_COURS;
            case CLOTURE -> actuel == StatutProgramme.EN_COURS || actuel == StatutProgramme.SUSPENDU;
        };
        if (!permis) {
            if (demande == StatutProgramme.EN_COURS) {
                throw new BusinessException("Le programme passe en cours après la validation du RAF et du Directeur exécutif");
            }
            throw new BusinessException("Ce changement de statut n'est pas possible depuis le statut actuel");
        }
        programme.setStatut(demande);
    }

    private Programme trouver(UUID id) {
        return programmeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Programme non trouvé : " + id));
    }

    private Projet trouverProjet(UUID id) {
        return projetRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Projet non trouvé : " + id));
    }

    private void appliquer(Programme programme, ProgrammeRequest request) {
        if (request.dateDebut() != null && request.dateFin() != null && request.dateFin().isBefore(request.dateDebut())) {
            throw new BusinessException("La date de fin ne peut pas précéder la date de début");
        }
        if (request.domaines().isEmpty()) {
            throw new BusinessException("Choisissez au moins un domaine d'intervention");
        }
        List<String> objectifs = request.objectifs().stream().map(String::trim).filter(o -> !o.isEmpty()).toList();
        if (objectifs.isEmpty()) {
            throw new BusinessException("Ajoutez au moins un objectif spécifique");
        }
        programme.setTitre(request.titre().trim());
        programme.setDescription(blanc(request.description()));
        programme.setObjectifGeneral(request.objectifGeneral().trim());
        programme.setDomaines(new java.util.ArrayList<>(request.domaines().stream().map(String::trim).filter(d -> !d.isEmpty()).distinct().toList()));
        programme.setZones(new java.util.ArrayList<>(request.zones() == null ? List.of()
                : request.zones().stream().map(String::trim).filter(z -> !z.isEmpty()).distinct().toList()));
        programme.setCoordinateurId(request.coordinateurId());
        programme.setDateDebut(request.dateDebut());
        programme.setDateFin(request.dateFin());

        // Objectifs et financements : remplacés en bloc (la fiche est enregistrée entière).
        programme.getObjectifs().clear();
        for (int i = 0; i < objectifs.size(); i++) {
            ProgrammeObjectif o = new ProgrammeObjectif();
            o.setProgramme(programme);
            o.setOrdre(i + 1);
            o.setLibelle(objectifs.get(i));
            programme.getObjectifs().add(o);
        }
        // Le programme n'a ni bailleur ni budget : ses anciennes lignes de financement ne sont plus modifiées.
    }

    private static UUID uuid(Object o) {
        return o == null ? null : o instanceof UUID u ? u : UUID.fromString(o.toString());
    }

    private static String blanc(String valeur) {
        return valeur == null || valeur.isBlank() ? null : valeur.trim();
    }

    private ProgrammeResponse toResponse(Programme p) {
        Integer duree = p.getDateDebut() != null && p.getDateFin() != null
                ? (int) ChronoUnit.MONTHS.between(p.getDateDebut(), p.getDateFin())
                : null;
        List<FinancementResponse> financements = programmeRepository.conventionsDesProjets(p.getId()).stream()
                .map(r -> new FinancementResponse(uuid(r[0]), uuid(r[1]), (String) r[2],
                        r[3] == null ? BigDecimal.ZERO : new BigDecimal(r[3].toString()), (String) r[4]))
                .toList();
        BigDecimal montantFinance = financements.stream()
                .map(FinancementResponse::montant)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new ProgrammeResponse(
                p.getId(), p.getCode(), p.getTitre(), p.getDescription(), p.getObjectifGeneral(),
                List.copyOf(p.getDomaines()),
                p.getObjectifs().stream().map(ProgrammeObjectif::getLibelle).toList(),
                List.copyOf(p.getZones()),
                financements, montantFinance, p.getCoordinateurId(), p.getStatut(),
                p.getDateDebut(), p.getDateFin(), duree,
                p.isValideRaf(), p.isValideSe(),
                programmeRepository.nombreDeProjets(p.getId()),
                programmeRepository.budgetDesProjets(p.getId()));
    }
}
