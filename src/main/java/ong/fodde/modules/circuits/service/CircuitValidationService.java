package ong.fodde.modules.circuits.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ong.fodde.modules.auth.entity.Role;
import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.circuits.entity.CircuitValidation;
import ong.fodde.modules.circuits.entity.EtapeDemande;
import ong.fodde.modules.circuits.entity.StatutEtape;
import ong.fodde.modules.circuits.entity.TypeCircuit;
import ong.fodde.modules.circuits.repository.CircuitValidationRepository;
import ong.fodde.modules.circuits.repository.EtapeDemandeRepository;
import ong.fodde.shared.exception.BusinessException;

/**
 * Moteur unique des circuits de validation. Le circuit de chaque type de demande est lu dans la
 * table circuit_validation ; à la soumission, ses étapes sont copiées pour la demande
 * (etape_demande). Les services de demandes gardent leurs statuts : ils demandent ici quelle
 * étape attend, qui peut décider, et enregistrent les décisions.
 *
 * <p>Règle générique : personne ne valide sa propre demande. Une étape dont le rôle appartient
 * au demandeur est sautée ; s'il ne reste aucune étape, une ligne de repli s'applique
 * (Directeur exécutif, ou contrôle financier du RAF pour les demandes du Directeur exécutif).
 * Le seuil de montant est prévu en base mais n'est pas utilisé : double validation systématique.
 */
@Service
@Transactional
public class CircuitValidationService {

    /** Avancement après une décision : étapes qui attendent encore, vide si la phase est terminée. */
    public record Avancement(boolean terminee, List<EtapeDemande> enAttente) {
    }

    /** Demande qui attend une décision de l'utilisateur. */
    public record DemandeAValider(TypeCircuit type, UUID demandeId, String phase, String libelleEtape) {
    }

    private final CircuitValidationRepository circuits;
    private final EtapeDemandeRepository etapes;

    public CircuitValidationService(CircuitValidationRepository circuits, EtapeDemandeRepository etapes) {
        this.circuits = circuits;
        this.etapes = etapes;
    }

    // ── Soumission ───────────────────────────────────────────────────────

    /**
     * Ouvre le circuit d'une demande pour une phase (DEMANDE, ou BON_COMMANDE pour un achat).
     * Une nouvelle soumission ferme les étapes encore ouvertes de la même phase.
     */
    public List<EtapeDemande> ouvrir(TypeCircuit type, UUID demandeId, User demandeur, String phase) {
        Set<String> rolesDemandeur = roles(demandeur);
        List<EtapeDemande> existantes = etapes.findByTypeDemandeAndDemandeId(type, demandeId);
        existantes.stream()
                .filter(e -> phase.equals(e.getPhase()) && e.getStatut() == StatutEtape.EN_ATTENTE)
                .forEach(e -> e.setStatut(StatutEtape.ANNULEE));

        List<CircuitValidation> actifs = circuits.findByActifTrueAndIsDeletedFalse();
        List<CircuitValidation> lignes = actifs.stream()
                .filter(c -> c.getTypeDemande() == type && phase.equals(c.getPhase()) && !c.isRepli())
                .filter(c -> c.getRoleDemandeur() == null || rolesDemandeur.contains(c.getRoleDemandeur()))
                .sorted(Comparator.comparingInt(CircuitValidation::getOrdre))
                .toList();
        if (lignes.isEmpty()) {
            throw new BusinessException("Aucun circuit de validation actif pour ce type de demande (" + type + ")");
        }

        List<EtapeDemande> nouvelles = new ArrayList<>();
        for (CircuitValidation c : lignes) {
            EtapeDemande e = copie(type, demandeId, demandeur, phase, c.getOrdre(), c);
            if (rolesDemandeur.contains(c.getRoleValideur())) {
                e.setStatut(StatutEtape.SAUTEE);
                e.setMotif("Personne ne valide sa propre demande");
            }
            nouvelles.add(e);
        }

        if (nouvelles.stream().noneMatch(e -> e.getStatut() == StatutEtape.EN_ATTENTE)) {
            CircuitValidation repli = repli(actifs, rolesDemandeur);
            int ordre = lignes.get(lignes.size() - 1).getOrdre() + 1;
            nouvelles.add(copie(type, demandeId, demandeur, phase, ordre, repli));
        }

        List<EtapeDemande> aEnregistrer = new ArrayList<>(existantes);
        aEnregistrer.addAll(nouvelles);
        etapes.saveAll(aEnregistrer);
        return courantes(nouvelles);
    }

    /** Ligne de repli : d'abord celle prévue pour le rôle du demandeur, sinon la ligne générale. */
    private static CircuitValidation repli(List<CircuitValidation> actifs, Set<String> rolesDemandeur) {
        return actifs.stream()
                .filter(c -> c.getTypeDemande() == TypeCircuit.TOUS && c.isRepli())
                .filter(c -> c.getRoleDemandeur() == null || rolesDemandeur.contains(c.getRoleDemandeur()))
                .filter(c -> !rolesDemandeur.contains(c.getRoleValideur()))
                .sorted(Comparator.comparing((CircuitValidation c) -> c.getRoleDemandeur() == null)
                        .thenComparingInt(CircuitValidation::getOrdre))
                .findFirst()
                .orElseThrow(() -> new BusinessException(
                        "Aucun valideur possible pour cette demande : complétez les circuits de validation"));
    }

    private static EtapeDemande copie(TypeCircuit type, UUID demandeId, User demandeur, String phase, int ordre,
                                      CircuitValidation c) {
        EtapeDemande e = new EtapeDemande();
        e.setTypeDemande(type);
        e.setDemandeId(demandeId);
        e.setDemandeurId(demandeur.getId());
        e.setPhase(phase);
        e.setOrdre(ordre);
        e.setRoleValideur(c.getRoleValideur());
        e.setLibelle(c.getLibelle());
        e.setStatut(StatutEtape.EN_ATTENTE);
        return e;
    }

    // ── Lecture ──────────────────────────────────────────────────────────

    /** Toutes les étapes de la demande, dans l'ordre (historique du circuit). */
    @Transactional(readOnly = true)
    public List<EtapeDemande> etapes(TypeCircuit type, UUID demandeId) {
        return etapes.findByTypeDemandeAndDemandeId(type, demandeId).stream()
                .sorted(Comparator.comparing(EtapeDemande::getPhase).thenComparingInt(EtapeDemande::getOrdre))
                .toList();
    }

    /** Étape(s) qui attendent une décision : la plus petite étape ouverte (plusieurs si en parallèle). */
    @Transactional(readOnly = true)
    public List<EtapeDemande> enAttente(TypeCircuit type, UUID demandeId) {
        return courantes(etapes.findByTypeDemandeAndDemandeId(type, demandeId));
    }

    /** Vrai si l'utilisateur a le rôle d'une étape qui attend et n'est pas le demandeur. */
    @Transactional(readOnly = true)
    public boolean peutDecider(User user, TypeCircuit type, UUID demandeId) {
        return etapeDe(user, enAttente(type, demandeId)) != null;
    }

    /** Demandes qui attendent une décision de l'utilisateur, tous types confondus. */
    @Transactional(readOnly = true)
    public List<DemandeAValider> aValider(User user) {
        Set<String> mesRoles = roles(user);
        if (mesRoles.isEmpty()) {
            return List.of();
        }
        Map<String, EtapeDemande> parDemande = new LinkedHashMap<>();
        for (EtapeDemande e : etapes.findByStatutAndRoleValideurIn(StatutEtape.EN_ATTENTE, mesRoles)) {
            parDemande.putIfAbsent(e.getTypeDemande() + ":" + e.getDemandeId(), e);
        }
        List<DemandeAValider> resultat = new ArrayList<>();
        for (EtapeDemande e : parDemande.values()) {
            EtapeDemande mienne = etapeDe(user, enAttente(e.getTypeDemande(), e.getDemandeId()));
            if (mienne != null) {
                resultat.add(new DemandeAValider(e.getTypeDemande(), e.getDemandeId(), mienne.getPhase(),
                        mienne.getLibelle()));
            }
        }
        return resultat;
    }

    // ── Décisions ────────────────────────────────────────────────────────

    /** Valide l'étape qui attend l'utilisateur. */
    public Avancement valider(TypeCircuit type, UUID demandeId, User user, String commentaire) {
        EtapeDemande e = decider(type, demandeId, user, StatutEtape.VALIDEE, commentaire);
        etapes.save(e);
        List<EtapeDemande> suite = enAttente(type, demandeId);
        return new Avancement(suite.isEmpty(), suite);
    }

    /** Rejet définitif, motif obligatoire : les autres étapes ouvertes sont fermées. */
    public void rejeter(TypeCircuit type, UUID demandeId, User user, String motif) {
        fermer(type, demandeId, user, motif, StatutEtape.REJETEE);
    }

    /** Renvoi au demandeur pour correction, motif obligatoire ; il pourra soumettre de nouveau. */
    public void renvoyer(TypeCircuit type, UUID demandeId, User user, String motif) {
        fermer(type, demandeId, user, motif, StatutEtape.RENVOYEE);
    }

    private void fermer(TypeCircuit type, UUID demandeId, User user, String motif, StatutEtape statut) {
        if (motif == null || motif.isBlank()) {
            throw new BusinessException("Indiquez le motif");
        }
        EtapeDemande e = decider(type, demandeId, user, statut, motif.trim());
        List<EtapeDemande> toutes = etapes.findByTypeDemandeAndDemandeId(type, demandeId);
        toutes.stream()
                .filter(x -> x != e && x.getStatut() == StatutEtape.EN_ATTENTE)
                .forEach(x -> x.setStatut(StatutEtape.ANNULEE));
        etapes.saveAll(toutes);
        etapes.save(e);
    }

    private EtapeDemande decider(TypeCircuit type, UUID demandeId, User user, StatutEtape statut, String motif) {
        List<EtapeDemande> ouvertes = enAttente(type, demandeId);
        if (ouvertes.isEmpty()) {
            throw new BusinessException("Cette demande n'attend plus de décision");
        }
        if (user.getId().equals(ouvertes.get(0).getDemandeurId())) {
            throw new AccessDeniedException("Vous ne pouvez pas valider votre propre demande");
        }
        EtapeDemande e = etapeDe(user, ouvertes);
        if (e == null) {
            throw new AccessDeniedException("Cette demande attend : " + ouvertes.stream()
                    .map(EtapeDemande::getLibelle).collect(Collectors.joining(", ")));
        }
        e.setStatut(statut);
        e.setMotif(motif);
        e.setDecidePar(user.getId());
        e.setDecideLe(LocalDateTime.now());
        return e;
    }

    /**
     * Reporte dans le moteur une décision prise par un service dont les règles ne passent pas
     * encore par le moteur (dépenses). Les étapes ouvertes du rôle donné (toutes si role est
     * null) prennent le statut indiqué ; aucun contrôle de rôle ici, le service l'a déjà fait.
     */
    public void reporter(TypeCircuit type, UUID demandeId, UUID decidePar, String role, StatutEtape statut,
                         String motif) {
        List<EtapeDemande> modifiees = etapes.findByTypeDemandeAndDemandeId(type, demandeId).stream()
                .filter(e -> e.getStatut() == StatutEtape.EN_ATTENTE)
                .filter(e -> role == null || role.equals(e.getRoleValideur()))
                .toList();
        LocalDateTime maintenant = LocalDateTime.now();
        String court = motif == null ? null : motif.length() > 500 ? motif.substring(0, 500) : motif;
        for (EtapeDemande e : modifiees) {
            e.setStatut(statut);
            e.setMotif(court);
            e.setDecidePar(decidePar);
            e.setDecideLe(maintenant);
        }
        if (!modifiees.isEmpty()) {
            etapes.saveAll(modifiees);
        }
    }

    // ── Outils ───────────────────────────────────────────────────────────

    /** Étapes ouvertes de plus petit ordre (dans la phase ouverte). */
    private static List<EtapeDemande> courantes(List<EtapeDemande> liste) {
        List<EtapeDemande> ouvertes = liste.stream().filter(e -> e.getStatut() == StatutEtape.EN_ATTENTE).toList();
        int min = ouvertes.stream().mapToInt(EtapeDemande::getOrdre).min().orElse(Integer.MAX_VALUE);
        return ouvertes.stream().filter(e -> e.getOrdre() == min).toList();
    }

    /** Étape ouverte que l'utilisateur peut décider, ou null (jamais sur sa propre demande). */
    private static EtapeDemande etapeDe(User user, List<EtapeDemande> ouvertes) {
        if (ouvertes.isEmpty() || user.getId().equals(ouvertes.get(0).getDemandeurId())) {
            return null;
        }
        Set<String> mesRoles = roles(user);
        return ouvertes.stream().filter(e -> mesRoles.contains(e.getRoleValideur())).findFirst().orElse(null);
    }

    private static Set<String> roles(User user) {
        return user.getRoles() == null ? Set.of()
                : user.getRoles().stream().map(Role::getNom).collect(Collectors.toSet());
    }
}
