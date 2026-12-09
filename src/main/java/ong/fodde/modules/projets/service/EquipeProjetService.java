package ong.fodde.modules.projets.service;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ong.fodde.modules.projets.dto.EquipeProjetDtos.AjoutMembre;
import ong.fodde.modules.projets.dto.EquipeProjetDtos.CandidatEquipe;
import ong.fodde.modules.projets.dto.EquipeProjetDtos.MembreEquipe;
import ong.fodde.modules.projets.entity.EquipeProjetEmploye;
import ong.fodde.modules.projets.entity.FonctionEquipe;
import ong.fodde.modules.projets.entity.Projet;
import ong.fodde.modules.projets.entity.StatutProjet;
import ong.fodde.modules.projets.repository.EquipeProjetEmployeRepository;
import ong.fodde.modules.projets.repository.ProjetRepository;
import ong.fodde.modules.rh.entity.Employe;
import ong.fodde.modules.rh.entity.Pole;
import ong.fodde.modules.rh.entity.StatutEmploye;
import ong.fodde.modules.rh.repository.EmployeRepository;
import ong.fodde.shared.exception.BusinessException;
import ong.fodde.shared.exception.ResourceNotFoundException;

/**
 * Équipe d'un projet, constituée par la RH à partir des fiches employés. Un seul chargé de
 * projet ; les autres profils, un ou plusieurs. La direction, l'administration et les finances
 * ne s'affectent pas à un projet, ni le responsable des programmes.
 */
@Service
@Transactional
public class EquipeProjetService {

    /** Projets lancés : seuls ceux-ci acceptent une équipe. */
    private static final Set<StatutProjet> LANCES = Set.of(
            StatutProjet.ACTIF, StatutProjet.SUSPENDU, StatutProjet.EN_CLOTURE);
    /** Départements exclus : direction, administration et finances. */
    private static final Set<Pole> POLES_EXCLUS = Set.of(Pole.DIRECTION, Pole.RAF);
    /** Le responsable des programmes pilote le portefeuille : il ne fait pas partie d'une équipe. */
    private static final String POSTE_RESPONSABLE_PROGRAMMES = "responsable des programmes";
    /** Les chauffeurs sont au département RAF (logistique), mais un projet peut en recruter. */
    private static final String POSTE_CHAUFFEUR = "chauffeur";

    private final EquipeProjetEmployeRepository equipes;
    private final ProjetRepository projets;
    private final EmployeRepository employes;

    public EquipeProjetService(EquipeProjetEmployeRepository equipes, ProjetRepository projets,
                               EmployeRepository employes) {
        this.equipes = equipes;
        this.projets = projets;
        this.employes = employes;
    }

    @Transactional(readOnly = true)
    public List<MembreEquipe> lister(UUID projetId) {
        projetOuErreur(projetId);
        return equipes.findByProjetId(projetId).stream()
                .map(m -> membre(employeOuErreur(m.getEmployeId()), m.getFonction()))
                .toList();
    }

    /** Fiches qui peuvent entrer dans l'équipe : affectables et pas encore dans cette équipe. */
    @Transactional(readOnly = true)
    public List<CandidatEquipe> candidats(UUID projetId) {
        projetOuErreur(projetId);
        Set<UUID> dejaDansLEquipe = equipes.findByProjetId(projetId).stream()
                .map(EquipeProjetEmploye::getEmployeId)
                .collect(Collectors.toSet());
        return employes.findAll().stream()
                .filter(e -> !dejaDansLEquipe.contains(e.getId()))
                .filter(this::affectable)
                .sorted(Comparator.comparing(Employe::getNom, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(Employe::getPrenom, String.CASE_INSENSITIVE_ORDER))
                .map(e -> new CandidatEquipe(e.getId(), e.getMatricule(), e.getNom(), e.getPrenom(),
                        e.getPoste(), e.getPole()))
                .toList();
    }

    public MembreEquipe ajouter(UUID projetId, AjoutMembre requete) {
        Projet projet = projetOuErreur(projetId);
        if (!LANCES.contains(projet.getStatut())) {
            throw new BusinessException("Une équipe ne s'affecte qu'à un projet lancé");
        }
        Employe employe = employeOuErreur(requete.employeId());
        if (!affectable(employe)) {
            throw new BusinessException(
                "Ce profil ne s'affecte pas à un projet : direction, administration, finances, "
                + "responsable des programmes, ou fiche sans département");
        }
        if (!equipes.findByProjetIdAndEmployeId(projetId, employe.getId()).isEmpty()) {
            throw new BusinessException("Cette personne fait déjà partie de l'équipe du projet");
        }
        if (requete.fonction() == FonctionEquipe.CHARGE_PROJET
                && equipes.findByProjetIdAndFonction(projetId, FonctionEquipe.CHARGE_PROJET).isPresent()) {
            throw new BusinessException("Le projet a déjà un chargé de projet");
        }

        EquipeProjetEmploye membre = new EquipeProjetEmploye();
        membre.setProjetId(projetId);
        membre.setEmployeId(employe.getId());
        membre.setFonction(requete.fonction());
        membre.setPosteSurProjet(requete.fonction() == FonctionEquipe.CHARGE_PROJET ? "Chargé de projet" : posteParDefaut(employe));
        membre.setDateDebut(projet.getDateDebut());
        membre.setDateFin(projet.getDateFin());
        equipes.save(membre);
        return membre(employe, requete.fonction());
    }

    public void retirer(UUID projetId, UUID employeId) {
        projetOuErreur(projetId);
        List<EquipeProjetEmploye> lignes = equipes.findByProjetIdAndEmployeId(projetId, employeId);
        if (lignes.isEmpty()) {
            throw new ResourceNotFoundException("Cette personne ne fait pas partie de l'équipe du projet");
        }
        equipes.deleteAll(lignes);
    }

    private boolean affectable(Employe e) {
        if (e.getStatut() == StatutEmploye.PARTI || e.getPole() == null) {
            return false;
        }
        String poste = e.getPoste() == null ? "" : e.getPoste().toLowerCase(Locale.FRENCH);
        if (poste.contains(POSTE_RESPONSABLE_PROGRAMMES)) {
            return false;
        }
        if (POLES_EXCLUS.contains(e.getPole())) {
            return poste.contains(POSTE_CHAUFFEUR);
        }
        return true;
    }

    /** Poste sur le projet déduit du poste de la fiche (ancien écran, sans choix du poste). */
    static String posteParDefaut(Employe e) {
        String poste = e.getPoste() == null ? "" : e.getPoste().toLowerCase(Locale.FRENCH);
        if (poste.contains("suivi")) return "Chargé de suivi-évaluation";
        if (poste.contains("superviseur")) return "Superviseur";
        if (poste.contains("animat")) return "Animateur";
        if (poste.contains("technic")) return "Technicien";
        if (poste.contains("responsable des programmes")) return "RP";
        return e.getPoste() == null ? "Membre" : e.getPoste();
    }

    private MembreEquipe membre(Employe e, FonctionEquipe fonction) {
        return new MembreEquipe(e.getId(), e.getMatricule(), e.getNom(), e.getPrenom(),
                e.getPoste(), e.getPole(), fonction);
    }

    private Projet projetOuErreur(UUID id) {
        return projets.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Projet introuvable : " + id));
    }

    private Employe employeOuErreur(UUID id) {
        return employes.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Employé introuvable : " + id));
    }
}
