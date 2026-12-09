package ong.fodde.modules.rh.service;

import static ong.fodde.modules.rh.service.RhSql.jour;
import static ong.fodde.modules.rh.service.RhSql.texte;
import static ong.fodde.modules.rh.service.RhSql.uuid;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import ong.fodde.modules.projets.entity.EquipeProjetEmploye;
import ong.fodde.modules.projets.entity.FonctionEquipe;
import ong.fodde.modules.projets.entity.Projet;
import ong.fodde.modules.projets.entity.StatutProjet;
import ong.fodde.modules.projets.repository.EquipeProjetEmployeRepository;
import ong.fodde.modules.projets.repository.ProjetRepository;
import ong.fodde.modules.rh.dto.RhRafDtos.Affectables;
import ong.fodde.modules.rh.dto.RhRafDtos.Affectation;
import ong.fodde.modules.rh.dto.RhRafDtos.AffectationRequete;
import ong.fodde.modules.rh.dto.RhRafDtos.EmployeAffectable;
import ong.fodde.modules.rh.dto.RhRafDtos.EquipeDetail;
import ong.fodde.modules.rh.dto.RhRafDtos.GroupeProgramme;
import ong.fodde.modules.rh.dto.RhRafDtos.ProjetEquipe;
import ong.fodde.modules.rh.entity.Employe;
import ong.fodde.modules.rh.entity.StatutEmploye;
import ong.fodde.modules.rh.repository.EmployeRepository;
import ong.fodde.shared.exception.BusinessException;
import ong.fodde.shared.exception.ResourceNotFoundException;

/**
 * Page Équipes projets de la RAF. Tout employé actif s'affecte (RP compris), dans la période du
 * projet, sans chevauchement pour un même employé sur un même projet ; une affectation peut dépasser
 * la fin du contrat (signalée à l'écran).
 */
@Service
@Transactional
public class RhEquipesService {

    public static final List<String> POSTES = List.of(
            "RP", "Chargé de projet", "Chargé de suivi-évaluation", "Superviseur", "Animateur", "Technicien",
            "Chauffeur");
    static final String CHARGE_DE_PROJET = "Chargé de projet";

    /** Projets lancés : seuls ceux-ci ont une équipe. */
    private static final Set<String> LANCES = Set.of("ACTIF", "SUSPENDU", "EN_CLOTURE");
    private static final Set<StatutProjet> LANCES_ENUM = Set.of(
            StatutProjet.ACTIF, StatutProjet.SUSPENDU, StatutProjet.EN_CLOTURE);

    /** Bailleur principal : celui de la plus grosse convention (sigle, sinon nom). */
    private static final String BAILLEUR =
            "(select coalesce(b.sigle, b.nom) from financements f join bailleurs b on b.id = f.bailleur_id "
            + "where f.projet_id = p.id and f.is_deleted = false order by f.montant_accorde desc, b.sigle limit 1)";

    /** Fin du dernier contrat de chaque employé (actif en priorité), vide pour un CDI. */
    private static final String CONTRAT =
            "left join lateral (select c.type_contrat, c.date_fin from contrats c where c.employe_id = e.id "
            + "and c.is_deleted = false order by (cast(c.statut as text) = 'ACTIF') desc, c.date_debut desc limit 1) c on true ";

    @PersistenceContext
    private EntityManager em;

    private final EquipeProjetEmployeRepository equipes;
    private final ProjetRepository projets;
    private final EmployeRepository employes;

    public RhEquipesService(EquipeProjetEmployeRepository equipes, ProjetRepository projets,
                            EmployeRepository employes) {
        this.equipes = equipes;
        this.projets = projets;
        this.employes = employes;
    }

    // ── Lecture ──────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public List<GroupeProgramme> projets() {
        List<Object[]> lignes = em.createNativeQuery(
                "select pr.id, pr.code, pr.titre, p.id, coalesce(p.nom_court, p.titre), " + BAILLEUR + ", "
                + "(select count(distinct q.employe_id) from equipe_projet_employes q where q.projet_id = p.id and q.is_deleted = false), "
                + "exists (select 1 from equipe_projet_employes q join employes e on e.id = q.employe_id " + CONTRAT
                + "  where q.projet_id = p.id and q.is_deleted = false and c.date_fin is not null and c.date_fin < p.date_fin) "
                + "from projets p left join programmes pr on pr.id = p.programme_id "
                + "where p.is_deleted = false and cast(p.statut as text) in (:lances) "
                + "order by pr.code nulls last, 5")
                .setParameter("lances", LANCES).getResultList();
        Map<UUID, GroupeProgramme> groupes = new LinkedHashMap<>();
        for (Object[] l : lignes) {
            UUID programme = uuid(l[0]);
            GroupeProgramme g = groupes.computeIfAbsent(programme,
                    k -> new GroupeProgramme(programme, texte(l[1]), texte(l[2]), new ArrayList<>()));
            g.projets().add(new ProjetEquipe(uuid(l[3]), texte(l[4]), texte(l[5]), RhSql.entier(l[6]),
                    Boolean.TRUE.equals(l[7])));
        }
        return List.copyOf(groupes.values());
    }

    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public EquipeDetail equipe(UUID projetId, LocalDate aujourdhui) {
        List<Object[]> entete = em.createNativeQuery(
                "select coalesce(p.nom_court, p.titre), " + BAILLEUR + ", p.date_debut, p.date_fin "
                + "from projets p where p.id = :id and p.is_deleted = false")
                .setParameter("id", projetId).getResultList();
        if (entete.isEmpty()) {
            throw new ResourceNotFoundException("Projet introuvable : " + projetId);
        }
        Object[] p = entete.get(0);
        LocalDate finProjet = jour(p[3]);

        List<Object[]> lignes = em.createNativeQuery(
                "select q.id, e.id, e.nom, e.prenom, q.poste_sur_projet, q.date_debut, q.date_fin, "
                + "cast(c.type_contrat as text), c.date_fin "
                + "from equipe_projet_employes q join employes e on e.id = q.employe_id " + CONTRAT
                + "where q.projet_id = :id and q.is_deleted = false "
                + "order by e.nom, e.prenom, q.date_debut")
                .setParameter("id", projetId)
                .getResultList();
        List<Affectation> affectations = new ArrayList<>();
        Set<UUID> membres = new HashSet<>();
        Set<UUID> avantFin = new HashSet<>();
        for (Object[] l : lignes) {
            UUID employe = uuid(l[1]);
            LocalDate finContrat = jour(l[8]);
            membres.add(employe);
            if (finContrat != null && finProjet != null && finContrat.isBefore(finProjet)) {
                avantFin.add(employe);
            }
            affectations.add(new Affectation(uuid(l[0]), employe, texte(l[2]), texte(l[3]), texte(l[4]),
                    jour(l[5]), jour(l[6]), texte(l[7]), finContrat));
        }
        affectations.sort(java.util.Comparator.comparingInt((Affectation x) -> rangPoste(x.poste())));
        return new EquipeDetail(projetId, texte(p[0]), texte(p[1]), jour(p[2]), finProjet, aujourdhui,
                membres.size(), avantFin.size(), affectations);
    }

    static int rangPoste(String poste) {
        int i = POSTES.indexOf(poste);
        return i < 0 ? POSTES.size() : i;
    }

    /** Employés actifs, avec leur poste et leur contrat, et les postes possibles sur un projet. */
    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public Affectables affectables() {
        List<Object[]> lignes = em.createNativeQuery(
                "select e.id, e.nom, e.prenom, e.poste, cast(c.type_contrat as text), c.date_fin "
                + "from employes e " + CONTRAT
                + "where e.is_deleted = false and cast(e.statut as text) = 'ACTIF' order by e.nom, e.prenom")
                .getResultList();
        List<EmployeAffectable> liste = lignes.stream()
                .map(l -> new EmployeAffectable(uuid(l[0]), texte(l[1]), texte(l[2]), texte(l[3]), texte(l[4]),
                        jour(l[5])))
                .toList();
        return new Affectables(liste, POSTES);
    }

    // ── Écriture ─────────────────────────────────────────────────────────

    public UUID affecter(UUID projetId, AffectationRequete r) {
        Projet projet = projetLance(projetId);
        if (r.employeId() == null) {
            throw new BusinessException("Choisissez l'employé");
        }
        Employe employe = employes.findById(r.employeId())
                .orElseThrow(() -> new ResourceNotFoundException("Employé introuvable : " + r.employeId()));
        if (employe.getStatut() != StatutEmploye.ACTIF || Boolean.TRUE.equals(employe.getIsDeleted())) {
            throw new BusinessException("Seul un employé actif peut être affecté");
        }
        EquipeProjetEmploye a = new EquipeProjetEmploye();
        a.setProjetId(projetId);
        a.setEmployeId(employe.getId());
        remplir(a, projet, r);
        return equipes.save(a).getId();
    }

    public void modifier(UUID affectationId, AffectationRequete r) {
        EquipeProjetEmploye a = affectation(affectationId);
        remplir(a, projetLance(a.getProjetId()), r);
        equipes.save(a);
    }

    public void retirer(UUID affectationId) {
        equipes.delete(affectation(affectationId));
    }

    private void remplir(EquipeProjetEmploye a, Projet projet, AffectationRequete r) {
        String poste = r.poste() == null ? "" : r.poste().trim();
        if (!POSTES.contains(poste)) {
            throw new BusinessException("Poste sur le projet inconnu : " + poste);
        }
        controlerDates(r.dateDebut(), r.dateFin(), projet.getDateDebut(), projet.getDateFin());
        boolean chevauche = equipes.findByProjetIdAndEmployeId(projet.getId(), a.getEmployeId()).stream()
                .filter(x -> !Boolean.TRUE.equals(x.getIsDeleted()))
                .filter(x -> a.getId() == null || !a.getId().equals(x.getId()))
                .anyMatch(x -> chevauchent(r.dateDebut(), r.dateFin(), x.getDateDebut(), x.getDateFin()));
        if (chevauche) {
            throw new BusinessException("Cet employé est déjà affecté à ce projet sur une période qui se chevauche");
        }
        FonctionEquipe fonction = CHARGE_DE_PROJET.equals(poste) ? FonctionEquipe.CHARGE_PROJET : FonctionEquipe.MEMBRE;
        if (fonction == FonctionEquipe.CHARGE_PROJET) {
            equipes.findByProjetIdAndFonction(projet.getId(), FonctionEquipe.CHARGE_PROJET)
                    .filter(x -> !x.getId().equals(a.getId()))
                    .ifPresent(x -> {
                        throw new BusinessException("Le projet a déjà un chargé de projet");
                    });
        }
        a.setPosteSurProjet(poste);
        a.setFonction(fonction);
        a.setDateDebut(r.dateDebut());
        a.setDateFin(r.dateFin());
    }

    /** Fin après début ; dates dans la période du projet. */
    static void controlerDates(LocalDate debut, LocalDate fin, LocalDate debutProjet, LocalDate finProjet) {
        if (debut == null) {
            throw new BusinessException("La date de début est obligatoire");
        }
        if (fin != null && fin.isBefore(debut)) {
            throw new BusinessException("La date de fin est avant la date de début");
        }
        if ((debutProjet != null && debut.isBefore(debutProjet))
                || (finProjet != null && (debut.isAfter(finProjet) || (fin != null && fin.isAfter(finProjet))))) {
            throw new BusinessException("Les dates doivent être comprises dans la période du projet");
        }
    }

    /** Deux périodes se chevauchent (fin vide : jusqu'à la fin du projet). */
    static boolean chevauchent(LocalDate d1, LocalDate f1, LocalDate d2, LocalDate f2) {
        boolean premiereAvant = f1 != null && f1.isBefore(d2);
        boolean secondeAvant = f2 != null && f2.isBefore(d1);
        return !premiereAvant && !secondeAvant;
    }

    private Projet projetLance(UUID id) {
        Projet p = projets.findById(id).orElseThrow(() -> new ResourceNotFoundException("Projet introuvable : " + id));
        if (!LANCES_ENUM.contains(p.getStatut())) {
            throw new BusinessException("Une équipe ne s'affecte qu'à un projet lancé");
        }
        return p;
    }

    private EquipeProjetEmploye affectation(UUID id) {
        return equipes.findById(id).orElseThrow(() -> new ResourceNotFoundException("Affectation introuvable : " + id));
    }
}
