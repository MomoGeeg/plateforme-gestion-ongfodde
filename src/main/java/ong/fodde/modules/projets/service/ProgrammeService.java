package ong.fodde.modules.projets.service;

import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ong.fodde.modules.projets.dto.ProgrammeDtos.ProgrammeRequest;
import ong.fodde.modules.projets.dto.ProgrammeDtos.ProgrammeResponse;
import ong.fodde.modules.projets.entity.Programme;
import ong.fodde.modules.projets.repository.ProgrammeRepository;
import ong.fodde.shared.exception.BusinessException;
import ong.fodde.shared.exception.ResourceNotFoundException;

@Service
public class ProgrammeService {

    private final ProgrammeRepository programmeRepository;

    public ProgrammeService(ProgrammeRepository programmeRepository) {
        this.programmeRepository = programmeRepository;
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

    private Programme trouver(UUID id) {
        return programmeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Programme non trouvé : " + id));
    }

    private void appliquer(Programme programme, ProgrammeRequest request) {
        if (request.dateDebut() != null && request.dateFin() != null && request.dateFin().isBefore(request.dateDebut())) {
            throw new BusinessException("La date de fin ne peut pas précéder la date de début");
        }
        programme.setCode(request.code());
        programme.setTitre(request.titre());
        programme.setDomaine(request.domaine());
        programme.setStatut(request.statut());
        programme.setDateDebut(request.dateDebut());
        programme.setDateFin(request.dateFin());
    }

    private ProgrammeResponse toResponse(Programme p) {
        Integer duree = p.getDateDebut() != null && p.getDateFin() != null
                ? (int) ChronoUnit.MONTHS.between(p.getDateDebut(), p.getDateFin())
                : null;
        return new ProgrammeResponse(
                p.getId(), p.getCode(), p.getTitre(), p.getDomaine(), p.getStatut(),
                p.getDateDebut(), p.getDateFin(), duree,
                programmeRepository.nombreDeProjets(p.getId()),
                programmeRepository.budgetDesProjets(p.getId()));
    }
}
