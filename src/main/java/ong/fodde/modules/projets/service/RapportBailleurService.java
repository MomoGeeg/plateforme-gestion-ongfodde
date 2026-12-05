package ong.fodde.modules.projets.service;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import ong.fodde.modules.financier.entity.Financement;
import ong.fodde.modules.financier.repository.FinancementRepository;
import ong.fodde.modules.ged.service.StockageFichierService;
import ong.fodde.modules.projets.entity.Projet;
import ong.fodde.modules.projets.entity.ProgrammeRapportBailleur;
import ong.fodde.modules.projets.entity.RapportBailleurAnnexe;
import ong.fodde.modules.projets.repository.BailleurRepository;
import ong.fodde.modules.projets.repository.ProgrammeRapportBailleurRepository;
import ong.fodde.modules.projets.repository.ProjetRepository;
import ong.fodde.modules.projets.repository.RapportBailleurAnnexeRepository;
import ong.fodde.shared.exception.BusinessException;
import ong.fodde.shared.exception.ResourceNotFoundException;

/** Rapports dus aux bailleurs : liste, dépôt du rapport et de ses annexes, téléchargement. */
@Service
@Transactional
public class RapportBailleurService {

    private static final Set<String> STATUTS_DEPOT = Set.of("DEPOSE", "TRANSMIS");

    private final ProgrammeRapportBailleurRepository rapports;
    private final RapportBailleurAnnexeRepository annexes;
    private final BailleurRepository bailleurs;
    private final ProjetRepository projets;
    private final FinancementRepository financements;
    private final StockageFichierService stockage;

    public RapportBailleurService(ProgrammeRapportBailleurRepository rapports, RapportBailleurAnnexeRepository annexes,
                                  BailleurRepository bailleurs, ProjetRepository projets,
                                  FinancementRepository financements, StockageFichierService stockage) {
        this.rapports = rapports;
        this.annexes = annexes;
        this.bailleurs = bailleurs;
        this.projets = projets;
        this.financements = financements;
        this.stockage = stockage;
    }

    public record ProjetRef(UUID id, String titre) {
    }

    public record AnnexeRef(UUID id, String nom, Long taille) {
    }

    public record RapportBailleurResponse(
            UUID id,
            String libelle,
            UUID bailleurId,
            String bailleurNom,
            LocalDate echeance,
            String statut,
            String typeRapport,
            UUID conventionId,
            String conventionLibelle,
            List<ProjetRef> projets,
            LocalDate periodeDebut,
            LocalDate periodeFin,
            String fichierNom,
            Long fichierTaille,
            boolean fichierDisponible,
            List<AnnexeRef> annexes,
            LocalDate dateEnvoi,
            String commentaire) {
    }

    public record FichierRapport(String nom, String contentType, byte[] contenu) {
    }

    @Transactional(readOnly = true)
    public List<RapportBailleurResponse> lister(UUID bailleurId, Integer annee) {
        List<ProgrammeRapportBailleur> liste = rapports.findAll().stream()
                .filter(r -> bailleurId == null || bailleurId.equals(r.getBailleurId()))
                .filter(r -> annee == null || r.getEcheance().getYear() == annee)
                .sorted(Comparator.comparing(ProgrammeRapportBailleur::getEcheance))
                .toList();
        return toResponses(liste);
    }

    /**
     * Dépôt du rapport : le fichier est obligatoire tant que le rapport n'a pas été déposé ; les annexes
     * s'ajoutent à celles déjà déposées.
     */
    public RapportBailleurResponse deposer(UUID id, String statut, String typeRapport, UUID conventionId,
                                           List<UUID> projetIds, LocalDate periodeDebut, LocalDate periodeFin,
                                           LocalDate dateEnvoi, String commentaire, MultipartFile fichier,
                                           List<MultipartFile> pjs) {
        ProgrammeRapportBailleur r = rapports.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Rapport introuvable : " + id));
        if (!STATUTS_DEPOT.contains(statut)) {
            throw new BusinessException("Le statut doit être Déposé ou Transmis");
        }
        boolean fichierPresent = (fichier != null && !fichier.isEmpty()) || r.getFichierChemin() != null;
        if (!fichierPresent) {
            throw new BusinessException("Ajoutez le fichier du rapport");
        }
        if (periodeDebut != null && periodeFin != null && periodeFin.isBefore(periodeDebut)) {
            throw new BusinessException("La fin de la période doit suivre son début");
        }

        r.setStatut(statut);
        r.setTypeRapport(blanc(typeRapport));
        r.setConventionId(conventionId);
        r.setPeriodeDebut(periodeDebut);
        r.setPeriodeFin(periodeFin);
        r.setDateEnvoi(dateEnvoi);
        r.setCommentaire(blanc(commentaire));
        r.setProjetIds(projetIds == null ? new java.util.HashSet<>() : new java.util.HashSet<>(projetIds));

        if (fichier != null && !fichier.isEmpty()) {
            String chemin = "rapports-bailleurs/" + r.getId() + "/" + UUID.randomUUID() + "-" + nettoyer(fichier.getOriginalFilename());
            depot(chemin, fichier);
            r.setFichierChemin(chemin);
            r.setFichierNom(fichier.getOriginalFilename());
            r.setFichierTaille(fichier.getSize());
        }
        rapports.save(r);

        for (MultipartFile pj : pjs == null ? List.<MultipartFile>of() : pjs) {
            if (pj == null || pj.isEmpty()) {
                continue;
            }
            String chemin = "rapports-bailleurs/" + r.getId() + "/annexes/" + UUID.randomUUID() + "-" + nettoyer(pj.getOriginalFilename());
            depot(chemin, pj);
            RapportBailleurAnnexe a = new RapportBailleurAnnexe();
            a.setRapportId(r.getId());
            a.setNom(pj.getOriginalFilename());
            a.setChemin(chemin);
            a.setTaille(pj.getSize());
            annexes.save(a);
        }
        return toResponses(List.of(r)).get(0);
    }

    @Transactional(readOnly = true)
    public FichierRapport telechargerFichier(UUID id) {
        ProgrammeRapportBailleur r = rapports.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Rapport introuvable : " + id));
        if (r.getFichierChemin() == null) {
            throw new ResourceNotFoundException("Aucun fichier déposé pour ce rapport");
        }
        return new FichierRapport(r.getFichierNom(), "application/octet-stream", stockage.lire(r.getFichierChemin()));
    }

    private void depot(String chemin, MultipartFile fichier) {
        try {
            stockage.deposer(chemin, fichier.getBytes(), fichier.getContentType());
        } catch (IOException e) {
            throw new BusinessException("Le fichier n'a pas pu être enregistré");
        }
    }

    private List<RapportBailleurResponse> toResponses(List<ProgrammeRapportBailleur> liste) {
        Map<UUID, String> nomsBailleurs = bailleurs.findAllById(liste.stream()
                        .map(ProgrammeRapportBailleur::getBailleurId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(b -> b.getId(), b -> b.getNom()));
        Map<UUID, Projet> projetsParId = projets.findAllById(liste.stream()
                        .flatMap(r -> r.getProjetIds().stream()).distinct().toList())
                .stream().collect(Collectors.toMap(Projet::getId, Function.identity()));
        Map<UUID, Financement> conventions = financements.findAllById(liste.stream()
                        .map(ProgrammeRapportBailleur::getConventionId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(Financement::getId, Function.identity()));

        List<RapportBailleurResponse> resultats = new ArrayList<>();
        for (ProgrammeRapportBailleur r : liste) {
            Financement convention = r.getConventionId() == null ? null : conventions.get(r.getConventionId());
            List<AnnexeRef> pjs = annexes.findByRapportIdOrderByCreatedAtAsc(r.getId()).stream()
                    .map(a -> new AnnexeRef(a.getId(), a.getNom(), a.getTaille())).toList();
            resultats.add(new RapportBailleurResponse(
                    r.getId(), r.getLibelle(), r.getBailleurId(),
                    r.getBailleurId() == null ? null : nomsBailleurs.get(r.getBailleurId()),
                    r.getEcheance(), r.getStatut(), r.getTypeRapport(),
                    r.getConventionId(),
                    convention == null ? null : convention.getReferenceConvention(),
                    r.getProjetIds().stream().map(pid -> projetsParId.get(pid))
                            .filter(Objects::nonNull).map(p -> new ProjetRef(p.getId(), p.getTitre())).toList(),
                    r.getPeriodeDebut(), r.getPeriodeFin(),
                    r.getFichierNom(), r.getFichierTaille(), r.getFichierChemin() != null,
                    pjs, r.getDateEnvoi(), r.getCommentaire()));
        }
        return resultats;
    }

    private static String blanc(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static String nettoyer(String nom) {
        return nom == null ? "fichier" : nom.replaceAll("[^A-Za-z0-9._-]", "_");
    }
}
