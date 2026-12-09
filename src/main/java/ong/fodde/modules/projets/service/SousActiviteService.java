package ong.fodde.modules.projets.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ong.fodde.modules.auth.entity.Role;
import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.auth.repository.UserRepository;
import ong.fodde.modules.circuits.dto.CircuitDtos.LigneAValider;
import ong.fodde.modules.circuits.entity.TypeCircuit;
import ong.fodde.modules.circuits.service.CircuitValidationService;
import ong.fodde.modules.circuits.service.CircuitValidationService.Avancement;
import ong.fodde.modules.financier.service.AvanceService;
import ong.fodde.modules.projets.dto.SousActiviteDtos.ActiviteParente;
import ong.fodde.modules.projets.dto.SousActiviteDtos.Compteurs;
import ong.fodde.modules.projets.dto.SousActiviteDtos.EtapeHistorique;
import ong.fodde.modules.projets.dto.SousActiviteDtos.FicheSousActivite;
import ong.fodde.modules.projets.dto.SousActiviteDtos.LigneBudget;
import ong.fodde.modules.projets.dto.SousActiviteDtos.LigneSousActivite;
import ong.fodde.modules.projets.dto.SousActiviteDtos.ListeSousActivites;
import ong.fodde.modules.projets.dto.SousActiviteDtos.PieceJointe;
import ong.fodde.modules.projets.entity.Activite;
import ong.fodde.modules.projets.entity.Perimetre;
import ong.fodde.modules.projets.entity.Projet;
import ong.fodde.modules.projets.entity.SousActiviteLigne;
import ong.fodde.modules.projets.entity.StatutActivite;
import ong.fodde.modules.projets.entity.StatutValidationActivite;
import ong.fodde.modules.projets.repository.ActiviteRepository;
import ong.fodde.modules.projets.repository.PerimetreRepository;
import ong.fodde.modules.projets.repository.PieceActiviteRepository;
import ong.fodde.modules.projets.repository.ProjetRepository;
import ong.fodde.modules.projets.repository.SousActiviteLigneRepository;
import ong.fodde.shared.exception.BusinessException;
import ong.fodde.shared.exception.ResourceNotFoundException;

/**
 * Sous-activités programmées par le terrain (rattachées à une activité du projet) et leur circuit
 * de validation : soumise, validée par le RP (chez la RAF), validée par la RAF, ou renvoyée.
 */
@Service
@Transactional
public class SousActiviteService {

    /** Statuts de chaque onglet de la liste. */
    private static final Map<String, Set<StatutValidationActivite>> ONGLETS = Map.of(
            "A_VALIDER", EnumSet.of(StatutValidationActivite.SOUMISE),
            "CHEZ_RAF", EnumSet.of(StatutValidationActivite.VALIDEE_RP),
            "VALIDEES", EnumSet.of(StatutValidationActivite.VALIDEE_RAF),
            "RENVOYEES", EnumSet.of(StatutValidationActivite.RENVOYEE),
            "TOUTES", EnumSet.allOf(StatutValidationActivite.class));

    /** Statuts qui comptent dans « Déjà programmé » : la sous-activité est encore en circuit. */
    private static final Set<StatutValidationActivite> EN_CIRCUIT = EnumSet.of(
            StatutValidationActivite.SOUMISE, StatutValidationActivite.VALIDEE_RP, StatutValidationActivite.VALIDEE_RAF);

    private final ActiviteRepository activiteRepository;
    private final ProjetRepository projetRepository;
    private final UserRepository userRepository;
    private final PerimetreRepository perimetreRepository;
    private final PieceActiviteRepository pieceRepository;
    private final SousActiviteLigneRepository ligneRepository;
    private final CircuitValidationService circuits;
    private final AvanceService avanceService;

    public SousActiviteService(ActiviteRepository activiteRepository, ProjetRepository projetRepository,
                               UserRepository userRepository, PerimetreRepository perimetreRepository,
                               PieceActiviteRepository pieceRepository, SousActiviteLigneRepository ligneRepository,
                               CircuitValidationService circuits, AvanceService avanceService) {
        this.activiteRepository = activiteRepository;
        this.projetRepository = projetRepository;
        this.userRepository = userRepository;
        this.perimetreRepository = perimetreRepository;
        this.pieceRepository = pieceRepository;
        this.ligneRepository = ligneRepository;
        this.circuits = circuits;
        this.avanceService = avanceService;
    }

    /**
     * Le comptable (ou la RAF) débloque les fonds d'une sous-activité validée : une avance est créée au nom
     * du responsable, pour le total demandé ; elle sera justifiée par dépôt de justificatifs, imputés aussitôt.
     */
    public UUID debloquerFonds(UUID id, User user) {
        Activite a = sousActivite(id);
        if (a.getStatutValidation() != StatutValidationActivite.VALIDEE_RAF) {
            throw new BusinessException("Seule une sous-activité validée par la RAF peut être décaissée");
        }
        BigDecimal total = total(ligneRepository.findByActiviteIdInAndIsDeletedFalseOrderByCreatedAtAsc(List.of(id)));
        if (total == null || total.signum() <= 0) {
            throw new BusinessException("Le budget de cette sous-activité est vide");
        }
        UUID beneficiaire = a.getResponsableId() != null ? a.getResponsableId() : a.getCreatedBy();
        if (beneficiaire == null) {
            throw new BusinessException("Cette sous-activité n'a pas de responsable à qui verser l'avance");
        }
        String motif = "Sous-activité " + (a.getCode() == null ? "" : a.getCode() + " ") + a.getTitre();
        return avanceService.creerPourSousActivite(id, beneficiaire, a.getProjetId(), total, motif.trim(), user.getId()).getId();
    }

    @Transactional(readOnly = true)
    public ListeSousActivites lister(String onglet, UUID projetId, String q, String mois) {
        List<Activite> toutes = activiteRepository.findByParentIdIsNotNullAndIsDeletedFalse();
        Compteurs compteurs = new Compteurs(
                compter(toutes, StatutValidationActivite.SOUMISE),
                compter(toutes, StatutValidationActivite.VALIDEE_RP),
                compter(toutes, StatutValidationActivite.VALIDEE_RAF),
                compter(toutes, StatutValidationActivite.RENVOYEE),
                toutes.size());

        Set<StatutValidationActivite> statuts = ONGLETS.getOrDefault(
                onglet == null ? "A_VALIDER" : onglet, ONGLETS.get("A_VALIDER"));
        String recherche = q == null ? "" : q.trim().toLowerCase();

        List<Activite> filtrees = toutes.stream()
                .filter(a -> statuts.contains(a.getStatutValidation()))
                .filter(a -> projetId == null || projetId.equals(a.getProjetId()))
                .filter(a -> mois == null || mois.isBlank()
                        || a.getDatePrevuDebut().toString().startsWith(mois))
                .sorted(Comparator.comparing(Activite::getSoumiseLe,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();

        Map<UUID, Projet> projets = projetsParId(filtrees);
        Map<UUID, User> users = utilisateursParId(filtrees.stream().map(Activite::getResponsableId).toList());
        Map<UUID, List<SousActiviteLigne>> lignes = lignesParActivite(filtrees);
        Map<UUID, Activite> parents = parentsParId(filtrees);

        List<LigneSousActivite> lignesListe = filtrees.stream()
                .map(a -> new LigneSousActivite(
                        a.getId(), a.getCode(), a.getTitre(),
                        parents.get(a.getParentId()) == null ? null : parents.get(a.getParentId()).getTitre(),
                        a.getResponsableId(),
                        nom(users.get(a.getResponsableId())),
                        roleLibelle(users.get(a.getResponsableId())),
                        a.getProjetId(),
                        projets.get(a.getProjetId()) == null ? null : projets.get(a.getProjetId()).getCode(),
                        projets.get(a.getProjetId()) == null ? null : projets.get(a.getProjetId()).getTitre(),
                        imputation(projets.get(a.getProjetId())),
                        a.getLieu(),
                        a.getDatePrevuDebut(), a.getDatePrevuFin(),
                        total(lignes.get(a.getId())),
                        a.getSoumiseLe(),
                        a.getStatutValidation()))
                .filter(l -> recherche.isEmpty()
                        || contient(l.titre(), recherche) || contient(l.code(), recherche)
                        || contient(l.responsableNom(), recherche))
                .toList();

        return new ListeSousActivites(compteurs, lignesListe);
    }

    @Transactional(readOnly = true)
    public FicheSousActivite fiche(UUID id) {
        Activite a = sousActivite(id);
        Activite parent = activiteRepository.findById(a.getParentId())
                .orElseThrow(() -> new ResourceNotFoundException("Activité parente introuvable"));
        Projet projet = projetRepository.findById(a.getProjetId()).orElse(null);

        List<Activite> freres = activiteRepository.findByParentIdAndIsDeletedFalse(parent.getId());
        Integer realise = freres.stream()
                .filter(f -> f.getStatut() == StatutActivite.REALISEE)
                .map(Activite::getParticipants).filter(Objects::nonNull).reduce(0, Integer::sum);
        Integer dejaProgramme = freres.stream()
                .filter(f -> !f.getId().equals(a.getId()) && EN_CIRCUIT.contains(f.getStatutValidation()))
                .map(Activite::getParticipantsPrevus).filter(Objects::nonNull).reduce(0, Integer::sum);
        Integer cette = a.getParticipantsPrevus();
        Integer reste = parent.getCibleValeur() == null ? null
                : parent.getCibleValeur() - realise - dejaProgramme - (cette == null ? 0 : cette);

        List<SousActiviteLigne> lignes = ligneRepository
                .findByActiviteIdInAndIsDeletedFalseOrderByCreatedAtAsc(List.of(a.getId()));

        Map<UUID, User> users = utilisateursParId(java.util.Arrays.asList(
                a.getResponsableId(), a.getValideRpPar(), a.getValideeParRaf(), superviseurId(a)));
        User responsable = users.get(a.getResponsableId());

        List<EtapeHistorique> historique = new java.util.ArrayList<>();
        if (a.getSoumiseLe() != null) {
            historique.add(new EtapeHistorique("Soumise", nom(responsable), a.getSoumiseLe(), null));
        }
        if (a.getDateValideRp() != null) {
            historique.add(new EtapeHistorique("Validée par le RP", nom(users.get(a.getValideRpPar())),
                    a.getDateValideRp(), null));
        }
        if (a.getDateValidationRaf() != null) {
            historique.add(new EtapeHistorique("Validée par la RAF", nom(users.get(a.getValideeParRaf())),
                    a.getDateValidationRaf(), null));
        }
        if (a.getStatutValidation() == StatutValidationActivite.RENVOYEE) {
            historique.add(new EtapeHistorique("Renvoyée", null, null, a.getMotifValidation()));
        }

        Map<UUID, Projet> projets = projet == null ? Map.of() : Map.of(projet.getId(), projet);
        return new FicheSousActivite(
                a.getId(), a.getCode(), a.getTitre(), a.getDescription(), a.getStatutValidation(),
                a.getSoumiseLe(), nom(responsable), roleLibelle(responsable),
                a.getProjetId(), projet == null ? null : projet.getCode(),
                projet == null ? null : projet.getTitre(),
                imputation(projets.get(a.getProjetId())),
                a.getLieu(), a.getDatePrevuDebut(), a.getDatePrevuFin(), a.getParticipantsPrevus(),
                nom(users.get(superviseurId(a))),
                new ActiviteParente(parent.getTitre(), parent.getCible(), parent.getCibleValeur(),
                        parent.getBudgetAlloue(), realise, dejaProgramme, cette, reste),
                lignes.stream().map(l -> new LigneBudget(l.getRubrique(), l.getQuantite(), l.getUnite(),
                        l.getPrixUnitaire(), l.getMontant())).toList(),
                total(lignes),
                pieceRepository.findByActiviteIdAndIsDeletedFalseOrderByCreatedAtAsc(a.getId()).stream()
                        .map(p -> new PieceJointe(p.getId(), p.getNom(), p.getTypeFichier(), p.getTaille())).toList(),
                historique.stream().sorted(Comparator.comparing(EtapeHistorique::date,
                        Comparator.nullsLast(Comparator.naturalOrder()))).toList());
    }

    /** Le RP valide et transmet la sous-activité à la RAF (étape lue dans le moteur des circuits). */
    public FicheSousActivite validerRp(UUID id, User user) {
        Activite a = sousActivite(id);
        if (a.getStatutValidation() != StatutValidationActivite.SOUMISE) {
            throw new BusinessException("Cette sous-activité n'attend pas la validation du RP");
        }
        return decider(a, user);
    }

    /** La RAF valide la sous-activité (étape lue dans le moteur des circuits). */
    public FicheSousActivite validerRaf(UUID id, User user) {
        Activite a = sousActivite(id);
        if (a.getStatutValidation() != StatutValidationActivite.VALIDEE_RP) {
            throw new BusinessException("Cette sous-activité n'attend pas la validation de la RAF");
        }
        return decider(a, user);
    }

    /** Valide l'étape qui attend l'utilisateur, quelle qu'elle soit (écrans fondés sur le moteur). */
    public FicheSousActivite valider(UUID id, User user) {
        Activite a = sousActivite(id);
        if (!EN_DECISION.contains(a.getStatutValidation())) {
            throw new BusinessException("Cette sous-activité n'attend plus de validation");
        }
        return decider(a, user);
    }

    /**
     * Le moteur vérifie le rôle et refuse la validation de sa propre demande ; le statut de la
     * sous-activité suit : chez la RAF après l'étape du RP, validée quand le circuit est terminé.
     */
    private FicheSousActivite decider(Activite a, User user) {
        assurerCircuit(a);
        Avancement avancement = circuits.valider(TypeCircuit.SOUS_ACTIVITE, a.getId(), user, null);
        LocalDateTime maintenant = LocalDateTime.now();
        if (a.getStatutValidation() == StatutValidationActivite.SOUMISE) {
            a.setValideRpPar(user.getId());
            a.setDateValideRp(maintenant);
            a.setStatutValidation(StatutValidationActivite.VALIDEE_RP);
        }
        if (avancement.terminee()) {
            a.setStatutValidation(StatutValidationActivite.VALIDEE_RAF);
            a.setValideeParRaf(user.getId());
            a.setDateValidationRaf(maintenant);
        }
        a.setMotifValidation(null);
        activiteRepository.save(a);
        return fiche(a.getId());
    }

    /** Renvoi à l'agent par le valideur attendu : le motif est obligatoire. */
    public FicheSousActivite renvoyer(UUID id, String motif, User user) {
        Activite a = sousActivite(id);
        if (!EN_DECISION.contains(a.getStatutValidation())) {
            throw new BusinessException("Cette sous-activité ne peut pas être renvoyée à ce stade");
        }
        if (motif == null || motif.isBlank()) {
            throw new BusinessException("Le motif du renvoi est obligatoire");
        }
        assurerCircuit(a);
        circuits.renvoyer(TypeCircuit.SOUS_ACTIVITE, a.getId(), user, motif.trim());
        a.setStatutValidation(StatutValidationActivite.RENVOYEE);
        a.setMotifValidation(motif.trim());
        activiteRepository.save(a);
        return fiche(id);
    }

    /** Détail d'une sous-activité pour les listes « À valider ». */
    @Transactional(readOnly = true)
    public java.util.Optional<LigneAValider> ligneAValider(UUID id) {
        return activiteRepository.findById(id).filter(a -> a.getParentId() != null).map(a -> {
            FicheSousActivite f = fiche(id);
            String projet = f.projetTitre() == null ? null
                    : f.imputation() == null ? f.projetTitre() : f.projetTitre() + " · " + f.imputation();
            LocalDateTime recue = a.getStatutValidation() == StatutValidationActivite.VALIDEE_RP
                    && a.getDateValideRp() != null ? a.getDateValideRp() : a.getSoumiseLe();
            return new LigneAValider(f.code(), f.titre(), f.responsableNom(), projet, f.totalDemande(), null, recue);
        });
    }

    /**
     * Sous-activité soumise avant le branchement du moteur et absente de la reprise : son circuit
     * est ouvert à la première décision (auteur inconnu, aucune étape sautée).
     */
    private void assurerCircuit(Activite a) {
        if (!circuits.etapes(TypeCircuit.SOUS_ACTIVITE, a.getId()).isEmpty()) {
            return;
        }
        if (a.getStatutValidation() != StatutValidationActivite.SOUMISE) {
            throw new BusinessException("Circuit de validation introuvable pour cette sous-activité");
        }
        User auteur = a.getCreatedBy() == null ? null : userRepository.findById(a.getCreatedBy()).orElse(null);
        if (auteur == null) {
            auteur = new User();
            auteur.setRoles(Set.of());
        }
        circuits.ouvrir(TypeCircuit.SOUS_ACTIVITE, a.getId(), auteur, "DEMANDE");
    }

    private static final Set<StatutValidationActivite> EN_DECISION =
            EnumSet.of(StatutValidationActivite.SOUMISE, StatutValidationActivite.VALIDEE_RP);

    private Activite sousActivite(UUID id) {
        return activiteRepository.findById(id)
                .filter(a -> a.getParentId() != null && !Boolean.TRUE.equals(a.getIsDeleted()))
                .orElseThrow(() -> new ResourceNotFoundException("Sous-activité introuvable : " + id));
    }

    private UUID superviseurId(Activite a) {
        if (a.getPerimetreId() == null) {
            return null;
        }
        return perimetreRepository.findById(a.getPerimetreId())
                .map(Perimetre::getSuperviseurId).orElse(null);
    }

    private Map<UUID, Projet> projetsParId(Collection<Activite> activites) {
        List<UUID> ids = activites.stream().map(Activite::getProjetId).distinct().toList();
        return projetRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Projet::getId, Function.identity()));
    }

    private Map<UUID, Activite> parentsParId(Collection<Activite> activites) {
        List<UUID> ids = activites.stream().map(Activite::getParentId).filter(Objects::nonNull).distinct().toList();
        return activiteRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Activite::getId, Function.identity()));
    }

    private Map<UUID, User> utilisateursParId(Collection<UUID> ids) {
        List<UUID> valides = ids.stream().filter(Objects::nonNull).distinct().toList();
        return userRepository.findAllById(valides).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
    }

    private Map<UUID, List<SousActiviteLigne>> lignesParActivite(Collection<Activite> activites) {
        List<UUID> ids = activites.stream().map(Activite::getId).toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return ligneRepository.findByActiviteIdInAndIsDeletedFalseOrderByCreatedAtAsc(ids).stream()
                .collect(Collectors.groupingBy(SousActiviteLigne::getActiviteId));
    }

    private long compter(List<Activite> activites, StatutValidationActivite statut) {
        return activites.stream().filter(a -> a.getStatutValidation() == statut).count();
    }

    private static BigDecimal total(List<SousActiviteLigne> lignes) {
        if (lignes == null || lignes.isEmpty()) {
            return null;
        }
        return lignes.stream().map(SousActiviteLigne::getMontant).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static String imputation(Projet projet) {
        if (projet == null || projet.getBailleurs() == null || projet.getBailleurs().isEmpty()) {
            return null;
        }
        return projet.getBailleurs().stream().map(b -> b.getNom()).sorted().collect(Collectors.joining(", "));
    }

    private static String nom(User u) {
        return u == null ? null : (u.getPrenom() + " " + u.getNom()).trim();
    }

    /** Premier rôle métier de l'utilisateur, lisible (« Responsable programmes »). */
    private static String roleLibelle(User u) {
        if (u == null || u.getRoles() == null) {
            return null;
        }
        return u.getRoles().stream().map(Role::getNom)
                .filter(n -> n != null && n.startsWith("ROLE_") && !"ROLE_ADMIN".equals(n))
                .findFirst()
                .map(n -> {
                    String texte = n.substring("ROLE_".length()).replace('_', ' ').toLowerCase();
                    return Character.toUpperCase(texte.charAt(0)) + texte.substring(1);
                })
                .orElse(null);
    }

    private static boolean contient(String valeur, String recherche) {
        return valeur != null && valeur.toLowerCase().contains(recherche);
    }
}
