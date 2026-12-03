package ong.fodde.modules.projets.service;

import java.math.BigDecimal;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ong.fodde.modules.projets.dto.ProgrammeDtos.FinancementRequest;
import ong.fodde.modules.projets.dto.ProgrammeDtos.FinancementResponse;
import ong.fodde.modules.projets.dto.ProgrammeDtos.ProgrammeRequest;
import ong.fodde.modules.projets.dto.ProgrammeDtos.ProgrammeResponse;
import ong.fodde.modules.projets.entity.Programme;
import ong.fodde.modules.projets.entity.ProgrammeFinancement;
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

    @Transactional(readOnly = true)
    public List<ProgrammeResponse> lister() {
        return programmeRepository.findAll().stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public ProgrammeResponse lire(UUID id) {
        return toResponse(trouver(id));
    }

    @Transactional
    public ProgrammeResponse creer(ProgrammeRequest request) {
        if (programmeRepository.existsByCode(request.code())) {
            throw new BusinessException("Un programme porte déjà le code " + request.code());
        }
        Programme programme = new Programme();
        appliquer(programme, request);
        return toResponse(programmeRepository.save(programme));
    }

    @Transactional
    public ProgrammeResponse modifier(UUID id, ProgrammeRequest request) {
        Programme programme = trouver(id);
        if (!programme.getCode().equals(request.code()) && programmeRepository.existsByCode(request.code())) {
            throw new BusinessException("Un programme porte déjà le code " + request.code());
        }
        appliquer(programme, request);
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

    /** Retire un projet du programme ; le projet reste, il n'est plus rattaché. */
    @Transactional
    public ProgrammeResponse detacher(UUID programmeId, UUID projetId) {
        Programme programme = trouver(programmeId);
        Projet projet = trouverProjet(projetId);
        if (!programme.getId().equals(projet.getProgrammeId())) {
            throw new BusinessException("Ce projet n'appartient pas à ce programme");
        }
        projet.setProgrammeId(null);
        projetRepository.save(projet);
        return toResponse(programme);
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
        programme.setCode(request.code().trim());
        programme.setTitre(request.titre().trim());
        programme.setDescription(blanc(request.description()));
        programme.setObjectifGeneral(request.objectifGeneral().trim());
        programme.setDomaines(new java.util.ArrayList<>(request.domaines().stream().map(String::trim).filter(d -> !d.isEmpty()).distinct().toList()));
        programme.setZones(new java.util.ArrayList<>(request.zones() == null ? List.of()
                : request.zones().stream().map(String::trim).filter(z -> !z.isEmpty()).distinct().toList()));
        programme.setCoordinateurId(request.coordinateurId());
        programme.setStatut(request.statut());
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
        programme.getFinancements().clear();
        if (request.financements() != null) {
            for (FinancementRequest f : request.financements()) {
                if (f.bailleurId() != null && !bailleurRepository.existsById(f.bailleurId())) {
                    throw new BusinessException("Bailleur introuvable");
                }
                ProgrammeFinancement ligne = new ProgrammeFinancement();
                ligne.setProgramme(programme);
                ligne.setBailleurId(f.bailleurId());
                ligne.setNumeroConvention(blanc(f.numeroConvention()));
                ligne.setMontant(f.montant());
                ligne.setFormatRapport(blanc(f.formatRapport()));
                programme.getFinancements().add(ligne);
            }
        }
    }

    private static String blanc(String valeur) {
        return valeur == null || valeur.isBlank() ? null : valeur.trim();
    }

    private ProgrammeResponse toResponse(Programme p) {
        Integer duree = p.getDateDebut() != null && p.getDateFin() != null
                ? (int) ChronoUnit.MONTHS.between(p.getDateDebut(), p.getDateFin())
                : null;
        List<FinancementResponse> financements = p.getFinancements().stream()
                .map(f -> new FinancementResponse(f.getId(), f.getBailleurId(), f.getNumeroConvention(),
                        f.getMontant(), f.getFormatRapport()))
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
                programmeRepository.nombreDeProjets(p.getId()),
                programmeRepository.budgetDesProjets(p.getId()));
    }
}
