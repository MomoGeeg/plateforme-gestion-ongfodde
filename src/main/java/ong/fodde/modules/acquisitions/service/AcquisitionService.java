package ong.fodde.modules.acquisitions.service;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ong.fodde.modules.acquisitions.dto.AcquisitionRequest;
import ong.fodde.modules.acquisitions.dto.AcquisitionResponse;
import ong.fodde.modules.acquisitions.dto.BonCommandeRequest;
import ong.fodde.modules.acquisitions.entity.Acquisition;
import ong.fodde.modules.acquisitions.entity.StatutAcquisition;
import ong.fodde.modules.acquisitions.repository.AcquisitionRepository;
import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.auth.repository.UserRepository;
import ong.fodde.modules.historique.dto.EtapeHistorique;
import ong.fodde.modules.historique.entity.TypeDemande;
import ong.fodde.modules.historique.service.HistoriqueService;
import ong.fodde.shared.securite.AccesPersonnel;
import ong.fodde.modules.projets.entity.Perimetre;
import ong.fodde.modules.projets.repository.PerimetreRepository;
import ong.fodde.modules.projets.repository.ProjetRepository;
import ong.fodde.shared.exception.BusinessException;
import ong.fodde.shared.exception.ResourceNotFoundException;

import static ong.fodde.shared.util.Prechargement.precharger;

/**
 * Circuit d'une acquisition :
 * demande (tout utilisateur), validation du RP et du RAF dans le même temps (APPROUVEE),
 * bon de commande du comptable (BON_COMMANDE), vérification du bon par le RAF et le
 * Directeur exécutif dans le même temps (CONFORME). Rejet possible à l'étape de validation
 * (RP ou RAF) et à celle du bon (RAF ou Directeur exécutif).
 */
@Service
@Transactional
public class AcquisitionService {

    private static final TypeDemande TYPE = TypeDemande.ACQUISITION;

    private final AcquisitionRepository acquisitionRepository;
    private final UserRepository userRepository;
    private final ProjetRepository projetRepository;
    private final HistoriqueService historiqueService;
    private final AccesPersonnel accesPersonnel;
    private final PerimetreRepository perimetreRepository;

    public AcquisitionService(AcquisitionRepository acquisitionRepository,
                               UserRepository userRepository,
                               ProjetRepository projetRepository,
                               HistoriqueService historiqueService,
                               AccesPersonnel accesPersonnel,
                               PerimetreRepository perimetreRepository) {
        this.acquisitionRepository = acquisitionRepository;
        this.userRepository = userRepository;
        this.projetRepository = projetRepository;
        this.historiqueService = historiqueService;
        this.accesPersonnel = accesPersonnel;
        this.perimetreRepository = perimetreRepository;
    }

    /** Historique de l'acquisition. Visible par le demandeur et par les acteurs du circuit. */
    @Transactional(readOnly = true)
    public List<EtapeHistorique> historique(UUID id, User user) {
        Acquisition a = getOrThrow(id);
        accesPersonnel.verifierUtilisateur(a.getSoumisParId(), user,
                "ROLE_RAF", "ROLE_RESPONSABLE_PROGRAMMES", "ROLE_COMPTABLE", "ROLE_SE", "ROLE_ADMIN");
        // Acquisitions traitées avant l'historique : la décision est connue, pas son auteur.
        List<EtapeHistorique> anciennes = a.getStatut() == StatutAcquisition.EN_ATTENTE
                ? List.of()
                : List.of(historiqueService.reconstituer(null, a.getStatut(), null, a.getMotifRejet(), null));
        EtapeHistorique creation = historiqueService.reconstituer(null, StatutAcquisition.EN_ATTENTE,
                a.getSoumisParId(), null, a.getCreatedAt());
        return historiqueService.historique(TYPE, id, creation, anciennes);
    }

    /** Tout utilisateur peut demander une acquisition, pour son projet ou pour un de ses périmètres. */
    public AcquisitionResponse creerAcquisition(AcquisitionRequest request, User demandeur) {
        Acquisition acq = new Acquisition();
        acq.setCodeActif(request.codeActif());
        acq.setDesignation(request.designation());
        acq.setJustification(request.justification());
        acq.setCategorie(request.categorie());
        if (request.perimetreId() != null) {
            Perimetre perimetre = perimetreRepository.findById(request.perimetreId())
                    .filter(p -> !Boolean.TRUE.equals(p.getIsDeleted()))
                    .orElseThrow(() -> new ResourceNotFoundException("Périmètre introuvable : " + request.perimetreId()));
            if (request.projetId() != null && !request.projetId().equals(perimetre.getProjetId())) {
                throw new BusinessException("Ce périmètre n'appartient pas au projet choisi");
            }
            acq.setPerimetreId(perimetre.getId());
            acq.setProjetId(perimetre.getProjetId());
        } else if (request.projetId() != null) {
            acq.setProjetId(request.projetId());
        } else {
            throw new BusinessException("Choisissez le projet ou le périmètre concerné");
        }
        if (projetRepository.findById(acq.getProjetId()).isEmpty()) {
            throw new ResourceNotFoundException("Projet introuvable : " + acq.getProjetId());
        }
        acq.setValeur(request.valeur());
        acq.setDateAcquisition(request.dateAcquisition());
        acq.setSoumisParId(demandeur.getId());
        acq.setStatut(StatutAcquisition.EN_ATTENTE);

        Acquisition saved = acquisitionRepository.save(acq);
        historiqueService.enregistrer(TYPE, saved.getId(), null, StatutAcquisition.EN_ATTENTE, demandeur.getId(), null);
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<AcquisitionResponse> listerToutesAcquisitions() {
        return toResponses(acquisitionRepository.findAll());
    }

    @Transactional(readOnly = true)
    public List<AcquisitionResponse> mesAcquisitions(UUID userId) {
        return toResponses(acquisitionRepository.findBySoumisParId(userId));
    }

    /** Validation par le responsable des programmes (une fois). */
    public AcquisitionResponse validerParRp(UUID id, UUID userId) {
        return valider(id, userId, true);
    }

    /** Validation par le RAF (une fois). */
    public AcquisitionResponse validerParRaf(UUID id, UUID userId) {
        return valider(id, userId, false);
    }

    private AcquisitionResponse valider(UUID id, UUID userId, boolean parRp) {
        Acquisition acq = getOrThrow(id);
        if (acq.getStatut() != StatutAcquisition.EN_ATTENTE) {
            throw new BusinessException("Cette acquisition n'attend plus de validation (statut : " + acq.getStatut() + ")");
        }
        if (parRp) {
            if (acq.isValideRp()) {
                throw new BusinessException("Cette acquisition est déjà validée par le responsable des programmes");
            }
            acq.setValideRp(true);
        } else {
            if (acq.isValideRaf()) {
                throw new BusinessException("Cette acquisition est déjà validée par le RAF");
            }
            acq.setValideRaf(true);
        }
        historiqueService.enregistrer(TYPE, id, StatutAcquisition.EN_ATTENTE, StatutAcquisition.EN_ATTENTE, userId,
                parRp ? "Validée par le responsable des programmes" : "Validée par le RAF");
        if (acq.isValideRp() && acq.isValideRaf()) {
            acq.setStatut(StatutAcquisition.APPROUVEE);
            historiqueService.enregistrer(TYPE, id, StatutAcquisition.EN_ATTENTE, StatutAcquisition.APPROUVEE, userId, null);
        }
        return toResponse(acquisitionRepository.save(acq));
    }

    /** Rejet de la demande par le RP ou le RAF, avant l'approbation. */
    public AcquisitionResponse rejeter(UUID id, String motif, UUID userId) {
        Acquisition acq = getOrThrow(id);
        if (acq.getStatut() != StatutAcquisition.EN_ATTENTE) {
            throw new BusinessException("Seule une acquisition EN_ATTENTE peut être rejetée (statut : " + acq.getStatut() + ")");
        }
        return rejeterAvec(acq, motif, userId);
    }

    /** Établissement du bon de commande par le comptable, sur une acquisition approuvée. */
    public AcquisitionResponse etablirBonCommande(UUID id, BonCommandeRequest req, UUID userId) {
        Acquisition acq = getOrThrow(id);
        if (acq.getStatut() != StatutAcquisition.APPROUVEE) {
            throw new BusinessException("Un bon de commande ne s'établit que sur une acquisition approuvée (statut : " + acq.getStatut() + ")");
        }
        acq.setBonNumero(req.numero().trim());
        acq.setBonFournisseur(req.fournisseur().trim());
        acq.setBonMontant(req.montant());
        acq.setBonDate(req.date());
        acq.setStatut(StatutAcquisition.BON_COMMANDE);
        Acquisition saved = acquisitionRepository.save(acq);
        historiqueService.enregistrer(TYPE, id, StatutAcquisition.APPROUVEE, StatutAcquisition.BON_COMMANDE, userId, null);
        return toResponse(saved);
    }

    /** Rejet du bon de commande par le RAF ou le Directeur exécutif (non conforme). */
    public AcquisitionResponse rejeterBon(UUID id, String motif, UUID userId) {
        Acquisition acq = getOrThrow(id);
        if (acq.getStatut() != StatutAcquisition.BON_COMMANDE) {
            throw new BusinessException("Seul un bon de commande établi peut être rejeté (statut : " + acq.getStatut() + ")");
        }
        return rejeterAvec(acq, motif, userId);
    }

    /** Vérification du bon par le RAF (une fois). */
    public AcquisitionResponse conformeParRaf(UUID id, UUID userId) {
        return verifierBon(id, userId, true);
    }

    /** Vérification du bon par le Directeur exécutif (une fois). */
    public AcquisitionResponse conformeParDe(UUID id, UUID userId) {
        return verifierBon(id, userId, false);
    }

    private AcquisitionResponse verifierBon(UUID id, UUID userId, boolean parRaf) {
        Acquisition acq = getOrThrow(id);
        if (acq.getStatut() != StatutAcquisition.BON_COMMANDE) {
            throw new BusinessException("Ce bon n'attend pas de vérification (statut : " + acq.getStatut() + ")");
        }
        if (parRaf) {
            if (acq.isConformeRaf()) {
                throw new BusinessException("Ce bon est déjà vérifié par le RAF");
            }
            acq.setConformeRaf(true);
        } else {
            if (acq.isConformeDe()) {
                throw new BusinessException("Ce bon est déjà vérifié par le Directeur exécutif");
            }
            acq.setConformeDe(true);
        }
        historiqueService.enregistrer(TYPE, id, StatutAcquisition.BON_COMMANDE, StatutAcquisition.BON_COMMANDE, userId,
                parRaf ? "Bon vérifié par le RAF" : "Bon vérifié par le Directeur exécutif");
        if (acq.isConformeRaf() && acq.isConformeDe()) {
            acq.setStatut(StatutAcquisition.CONFORME);
            historiqueService.enregistrer(TYPE, id, StatutAcquisition.BON_COMMANDE, StatutAcquisition.CONFORME, userId, null);
        }
        return toResponse(acquisitionRepository.save(acq));
    }

    private AcquisitionResponse rejeterAvec(Acquisition acq, String motif, UUID userId) {
        if (motif == null || motif.isBlank()) {
            throw new BusinessException("Le motif de rejet est obligatoire");
        }
        StatutAcquisition avant = acq.getStatut();
        acq.setStatut(StatutAcquisition.REJETEE);
        acq.setMotifRejet(motif);
        Acquisition saved = acquisitionRepository.save(acq);
        historiqueService.enregistrer(TYPE, acq.getId(), avant, StatutAcquisition.REJETEE, userId, motif);
        return toResponse(saved);
    }

    /** Conversion d'une liste : projets et auteurs chargés en une requête chacun. */
    private List<AcquisitionResponse> toResponses(List<Acquisition> acquisitions) {
        precharger(projetRepository, acquisitions, Acquisition::getProjetId);
        precharger(userRepository, acquisitions, Acquisition::getSoumisParId);
        return acquisitions.stream().map(this::toResponse).toList();
    }

    private Acquisition getOrThrow(UUID id) {
        return acquisitionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Acquisition introuvable : " + id));
    }

    private AcquisitionResponse toResponse(Acquisition a) {
        String projetCode = projetRepository.findById(a.getProjetId())
                .map(p -> p.getCode())
                .orElse(null);

        String soumisPar = a.getSoumisParId() != null
                ? userRepository.findById(a.getSoumisParId())
                        .map(u -> u.getPrenom() + " " + u.getNom())
                        .orElse(null)
                : null;

        return new AcquisitionResponse(
                a.getId(),
                a.getCodeActif(),
                a.getDesignation(),
                a.getJustification(),
                a.getCategorie(),
                a.getProjetId(),
                projetCode,
                a.getValeur(),
                a.getDateAcquisition(),
                a.getSoumisParId(),
                soumisPar,
                a.getStatut(),
                a.getMotifRejet(),
                a.getCreatedAt(),
                a.getPerimetreId(),
                a.getPerimetreId() == null ? null : perimetreRepository.findById(a.getPerimetreId())
                        .map(Perimetre::getNom).orElse(null),
                a.isValideRp(),
                a.isValideRaf(),
                a.getBonNumero(),
                a.getBonFournisseur(),
                a.getBonMontant(),
                a.getBonDate(),
                a.isConformeRaf(),
                a.isConformeDe()
        );
    }
}
