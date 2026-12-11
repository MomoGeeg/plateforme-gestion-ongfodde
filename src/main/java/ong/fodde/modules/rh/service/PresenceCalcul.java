package ong.fodde.modules.rh.service;

import static ong.fodde.modules.rh.service.RhSql.jour;
import static ong.fodde.modules.rh.service.RhSql.texte;
import static ong.fodde.modules.rh.service.RhSql.uuid;

import java.sql.Time;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import ong.fodde.modules.rh.dto.PresenceDtos.EmployePresence;
import ong.fodde.modules.rh.dto.PresenceDtos.Horaires;
import ong.fodde.modules.rh.dto.PresenceDtos.JustificatifJour;
import ong.fodde.modules.rh.dto.PresenceDtos.Seuils;
import ong.fodde.modules.rh.dto.PresenceDtos.StatutPresence;
import ong.fodde.modules.rh.dto.PresenceDtos.Suivi;

/**
 * Statut du jour, CALCULÉ (jamais saisi), dans cet ordre :
 * JUSTIFIÉ si un congé approuvé ou un ordre de mission validé couvre la date (motif : type de congé
 * ou « Mission · OM-… ») ; ABSENT sans pointage ; EN RETARD si l'arrivée dépasse l'heure d'entrée
 * plus la tolérance (écart compté depuis l'heure d'entrée) ; À L'HEURE sinon.
 * Week-ends, jours fériés, jours à venir et jours avant l'embauche ne comptent pas.
 */
@Component
public class PresenceCalcul {

    /** Statuts de mission qui valent ordre de mission validé. */
    static final List<String> MISSIONS_VALIDEES = List.of("VALIDEE", "PRETE", "VALIDEE_RAF");

    @PersistenceContext
    private EntityManager em;

    private final CalendrierConges calendrier;

    public PresenceCalcul(CalendrierConges calendrier) {
        this.calendrier = calendrier;
    }

    public record Parametres(Horaires horaires, Seuils seuils) {
    }

    /** Fiche active (avec un compte), sa date d'embauche et son compte. */
    public record Fiche(EmployePresence employe, LocalDate embauche, UUID userId) {
    }

    /** Journée calculée d'un employé (jour ouvré seulement), avec son justificatif éventuel. */
    public record Journee(LocalDate date, StatutPresence statut, LocalTime arrivee, LocalTime depart,
                          Integer ecartMin, String motif, JustificatifJour justificatif) {
        boolean present() {
            return statut == StatutPresence.A_L_HEURE || statut == StatutPresence.EN_RETARD;
        }

        /** Retard couvert par un justificatif validé : ne compte plus pour le seuil « à suivre ». */
        public boolean retardJustifie() {
            return statut == StatutPresence.EN_RETARD && justificatif != null && "VALIDE".equals(justificatif.statut());
        }

        /** Oui : jour justifié (congé, mission, justificatif validé) ou retard justifié. */
        public boolean justifie() {
            return statut == StatutPresence.JUSTIFIE || retardJustifie();
        }

        /**
         * Applique un justificatif : validé sur une absence, le jour devient Justifié avec le texte comme
         * motif ; sinon il est seulement rattaché au jour.
         */
        Journee avec(JustificatifJour j) {
            if (j == null) {
                return this;
            }
            if (statut == StatutPresence.ABSENT && "VALIDE".equals(j.statut())) {
                return new Journee(date, StatutPresence.JUSTIFIE, arrivee, depart, null, j.texte(), j);
            }
            return new Journee(date, statut, arrivee, depart, ecartMin, motif, j);
        }
    }

    /** Période calculée : jours ouvrés comptés, fériés de la période, journées par employé. */
    public record Periode(Parametres parametres, Map<LocalDate, String> feries, List<LocalDate> ouvres,
                          List<Fiche> fiches, Map<UUID, Map<LocalDate, Journee>> journees) {
        public Map<LocalDate, Journee> de(UUID employeId) {
            return journees.getOrDefault(employeId, Map.of());
        }
    }

    record Justification(LocalDate du, LocalDate au, String motif) {
        boolean couvre(LocalDate j) {
            return !j.isBefore(du) && !j.isAfter(au);
        }
    }

    record Pointage(LocalTime arrivee, LocalTime depart) {
    }

    // ── Règles pures (testées sans base) ─────────────────────────────────

    static Journee journee(LocalDate date, Justification justification, Pointage pointage, Horaires h) {
        if (justification != null) {
            return new Journee(date, StatutPresence.JUSTIFIE,
                    pointage == null ? null : pointage.arrivee(), pointage == null ? null : pointage.depart(),
                    null, justification.motif(), null);
        }
        if (pointage == null || pointage.arrivee() == null) {
            return new Journee(date, StatutPresence.ABSENT, null, pointage == null ? null : pointage.depart(),
                    null, pointage == null ? "Aucun pointage" : "Arrivée non pointée", null);
        }
        LocalTime limite = h.entree().plusMinutes(h.toleranceMin());
        if (pointage.arrivee().isAfter(limite)) {
            int ecart = (int) Duration.between(h.entree(), pointage.arrivee()).toMinutes();
            return new Journee(date, StatutPresence.EN_RETARD, pointage.arrivee(), pointage.depart(), ecart, null, null);
        }
        return new Journee(date, StatutPresence.A_L_HEURE, pointage.arrivee(), pointage.depart(), null, null, null);
    }

    /** Jours à l'heure / jours présents, en %, arrondi ; null sans aucun jour de présence. */
    static Integer ponctualite(int aLHeure, int enRetard) {
        int presents = aLHeure + enRetard;
        return presents == 0 ? null : (int) Math.round(aLHeure * 100.0 / presents);
    }

    static Suivi suivi(int enRetard, int absent, int presents, Seuils s) {
        if (enRetard >= s.retards() || absent >= s.absences()) {
            return Suivi.A_SUIVRE;
        }
        // Un mois entièrement justifié (congé, mission) est « Normal », pas « Absent tout le mois ».
        return presents == 0 && absent > 0 ? Suivi.ABSENT_TOUT_LE_MOIS : Suivi.NORMAL;
    }

    static String motifConge(String type) {
        return switch (type == null ? "" : type) {
            case "ANNUEL" -> "Congé annuel";
            case "MALADIE" -> "Congé maladie";
            case "MATERNITE" -> "Congé maternité";
            case "PATERNITE" -> "Congé paternité";
            case "SANS_SOLDE" -> "Congé sans solde";
            case "RECUPERATION" -> "Récupération";
            case "MISSION" -> "Mission";
            case "EXCEPTIONNEL" -> "Permission accordée";
            default -> "Congé";
        };
    }

    // ── Lecture ──────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public Parametres parametres() {
        @SuppressWarnings("unchecked")
        List<Object[]> lignes = em.createNativeQuery(
                "select cle, valeur from parametres_financiers where cle like 'presence\\_%'").getResultList();
        Map<String, String> p = new HashMap<>();
        for (Object[] l : lignes) {
            p.put(texte(l[0]), texte(l[1]));
        }
        return new Parametres(
                new Horaires(heure(p.get("presence_heure_entree"), LocalTime.of(8, 0)),
                        entier(p.get("presence_tolerance_min"), 15),
                        heure(p.get("presence_heure_depart"), LocalTime.of(17, 15))),
                new Seuils(entier(p.get("presence_seuil_retards"), 4), entier(p.get("presence_seuil_absences"), 2)));
    }

    /**
     * Fiches actives reliées à un compte (les employés sans compte ne sont pas suivis pour l'instant),
     * dans l'ordre des services puis des noms (comme les autres pages RH).
     */
    @Transactional(readOnly = true)
    public List<Fiche> fiches(UUID seulement) {
        jakarta.persistence.Query q = em.createNativeQuery(
                "select e.id, e.matricule, e.nom, e.prenom, e.poste, coalesce(e.departement, e.service), e.site, "
                + "e.date_embauche, e.user_id from employes e join users u on u.id = e.user_id and u.is_deleted = false "
                + "where e.is_deleted = false and cast(e.statut as text) = 'ACTIF'"
                + (seulement == null ? "" : " and e.id = :id"));
        if (seulement != null) {
            q.setParameter("id", seulement);
        }
        @SuppressWarnings("unchecked")
        List<Object[]> lignes = q.getResultList();
        List<Fiche> fiches = new ArrayList<>();
        for (Object[] l : lignes) {
            fiches.add(new Fiche(new EmployePresence(uuid(l[0]), texte(l[1]), texte(l[2]), texte(l[3]),
                    texte(l[4]), texte(l[5]), texte(l[6])), jour(l[7]), uuid(l[8])));
        }
        fiches.sort(Comparator.comparingInt((Fiche f) -> RhEmployesService.rangService(f.employe().service()))
                .thenComparing(f -> nonVide(f.employe().nom()), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(f -> nonVide(f.employe().prenom()), String.CASE_INSENSITIVE_ORDER));
        return fiches;
    }

    /**
     * Calcule les journées de [du, au] ; les jours après « jusquA » (aujourd'hui) ne sont pas comptés.
     * seulement : un employé, ou null pour toutes les fiches actives.
     */
    @Transactional(readOnly = true)
    public Periode calculer(LocalDate du, LocalDate au, LocalDate jusquA, UUID seulement) {
        Parametres parametres = parametres();
        Map<LocalDate, String> feries = feries(du, au);
        Set<LocalDate> joursFeries = feries.keySet();
        LocalDate fin = au.isAfter(jusquA) ? jusquA : au;
        List<LocalDate> ouvres = new ArrayList<>();
        for (LocalDate j = du; !j.isAfter(fin); j = j.plusDays(1)) {
            if (CalendrierConges.ouvre(j, joursFeries)) {
                ouvres.add(j);
            }
        }
        List<Fiche> fiches = fiches(seulement);
        Map<UUID, List<Justification>> justifications = justifications(du, au);
        Map<UUID, Map<LocalDate, Pointage>> pointages = pointages(du, au);
        Map<String, JustificatifJour> justificatifs = justificatifs(du, au);

        Map<UUID, Map<LocalDate, Journee>> journees = new HashMap<>();
        for (Fiche f : fiches) {
            UUID id = f.employe().id();
            Map<LocalDate, Journee> parJour = new LinkedHashMap<>();
            List<Justification> js = justifications.getOrDefault(id, List.of());
            Map<LocalDate, Pointage> ps = pointages.getOrDefault(id, Map.of());
            for (LocalDate j : ouvres) {
                if (f.embauche() != null && j.isBefore(f.embauche())) {
                    continue;
                }
                Justification justif = js.stream().filter(x -> x.couvre(j)).findFirst().orElse(null);
                parJour.put(j, journee(j, justif, ps.get(j), parametres.horaires()).avec(justificatifs.get(id + "|" + j)));
            }
            journees.put(id, parJour);
        }
        return new Periode(parametres, feries, ouvres, fiches, journees);
    }

    /** Jours ouvrés d'un mois entier (sans tenir compte d'aujourd'hui). */
    @Transactional(readOnly = true)
    public int joursOuvres(LocalDate du, LocalDate au) {
        return calendrier.joursOuvres(du, au);
    }

    @SuppressWarnings("unchecked")
    private Map<LocalDate, String> feries(LocalDate du, LocalDate au) {
        List<Object[]> lignes = em.createNativeQuery(
                "select jour, libelle from jours_feries where jour between :du and :au")
                .setParameter("du", du).setParameter("au", au).getResultList();
        Map<LocalDate, String> m = new HashMap<>();
        for (Object[] l : lignes) {
            m.put(jour(l[0]), texte(l[1]));
        }
        return m;
    }

    /**
     * Congés approuvés et ordres de mission validés qui touchent la période. Une mission couvre son
     * équipe (mission_participants, fiches employés) ; sans équipe, la fiche du demandeur
     * (missions.employe_id est un compte utilisateur).
     */
    @SuppressWarnings("unchecked")
    private Map<UUID, List<Justification>> justifications(LocalDate du, LocalDate au) {
        Map<UUID, List<Justification>> m = new HashMap<>();
        List<Object[]> conges = em.createNativeQuery(
                "select employe_id, cast(type_conge as text), date_debut, date_fin from demandes_conge "
                + "where is_deleted = false and cast(statut as text) = 'APPROUVE' "
                + "and date_debut <= :au and date_fin >= :du")
                .setParameter("du", du).setParameter("au", au).getResultList();
        for (Object[] l : conges) {
            m.computeIfAbsent(uuid(l[0]), k -> new ArrayList<>())
                    .add(new Justification(jour(l[2]), jour(l[3]), motifConge(texte(l[1]))));
        }
        List<Object[]> missions = em.createNativeQuery(
                "select x.employe_id, m.reference, m.date_debut, m.date_fin from missions m "
                + "join (select mission_id, employe_id from mission_participants "
                + "      union select m2.id, e.id from missions m2 join employes e on e.user_id = m2.employe_id "
                + "      where not exists (select 1 from mission_participants p where p.mission_id = m2.id)) x "
                + "on x.mission_id = m.id "
                + "where cast(m.statut as text) in (:statuts) and m.date_debut <= :au and m.date_fin >= :du")
                .setParameter("statuts", MISSIONS_VALIDEES).setParameter("du", du).setParameter("au", au)
                .getResultList();
        for (Object[] l : missions) {
            String ref = texte(l[1]);
            m.computeIfAbsent(uuid(l[0]), k -> new ArrayList<>())
                    .add(new Justification(jour(l[2]), jour(l[3]), ref == null ? "Mission" : "Mission · " + ref));
        }
        return m;
    }

    /**
     * Justificatif à montrer pour chaque employé et jour (clé « employeId|date ») : celui en attente ou
     * validé s'il existe, sinon le dernier refusé.
     */
    @SuppressWarnings("unchecked")
    private Map<String, JustificatifJour> justificatifs(LocalDate du, LocalDate au) {
        List<Object[]> lignes = em.createNativeQuery(
                "select employe_id, date, id, statut, texte, motif_refus, document_chemin is not null "
                + "from justificatifs_presence where date between :du and :au "
                + "order by (statut = 'REFUSE'), created_at desc")
                .setParameter("du", du).setParameter("au", au).getResultList();
        Map<String, JustificatifJour> m = new HashMap<>();
        for (Object[] l : lignes) {
            m.putIfAbsent(uuid(l[0]) + "|" + jour(l[1]), new JustificatifJour(uuid(l[2]), texte(l[3]), texte(l[4]),
                    texte(l[5]), Boolean.TRUE.equals(l[6])));
        }
        return m;
    }

    @SuppressWarnings("unchecked")
    private Map<UUID, Map<LocalDate, Pointage>> pointages(LocalDate du, LocalDate au) {
        List<Object[]> lignes = em.createNativeQuery(
                "select employe_id, date, heure_arrivee, heure_depart from pointages where date between :du and :au")
                .setParameter("du", du).setParameter("au", au).getResultList();
        Map<UUID, Map<LocalDate, Pointage>> m = new HashMap<>();
        for (Object[] l : lignes) {
            m.computeIfAbsent(uuid(l[0]), k -> new HashMap<>()).put(jour(l[1]), new Pointage(heure(l[2]), heure(l[3])));
        }
        return m;
    }

    static LocalTime heure(Object o) {
        if (o == null) {
            return null;
        }
        return o instanceof LocalTime t ? t : ((Time) o).toLocalTime();
    }

    private static LocalTime heure(String s, LocalTime defaut) {
        try {
            return s == null || s.isBlank() ? defaut : LocalTime.parse(s.trim());
        } catch (RuntimeException e) {
            return defaut;
        }
    }

    private static int entier(String s, int defaut) {
        try {
            return s == null || s.isBlank() ? defaut : Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return defaut;
        }
    }

    static String nonVide(String s) {
        return s == null ? "" : s;
    }
}
