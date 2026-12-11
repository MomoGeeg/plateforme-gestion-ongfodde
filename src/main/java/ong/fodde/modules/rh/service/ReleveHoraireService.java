package ong.fodde.modules.rh.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * Relevés horaires → ligne du jour (première arrivée, dernier départ), puis enregistrement dans
 * pointages. Réutilisable : import de fichier aujourd'hui, réception depuis la pointeuse plus tard.
 * Une ligne par employé et par jour (contrainte unique) : un réimport ou un envoi en double met la
 * ligne à jour ; l'ancienne valeur part dans pointages_historique (trigger).
 */
@Service
@Transactional
public class ReleveHoraireService {

    /** Origine d'un pointage (colonne pointages.source). */
    public enum Source { IMPORT, CORRECTION_RAF, POINTEUSE }

    /** Un passage à la pointeuse, ou une heure lue dans un fichier. */
    public record Releve(UUID employeId, LocalDateTime instant) {
    }

    /** Ligne du jour : première arrivée, dernier départ (null s'il n'y a qu'un relevé). */
    public record LigneJour(UUID employeId, LocalDate date, LocalTime arrivee, LocalTime depart) {
    }

    public record Bilan(int crees, int misAJour) {
    }

    @PersistenceContext
    private EntityManager em;

    private final VerrouPresences verrou;

    public ReleveHoraireService(VerrouPresences verrou) {
        this.verrou = verrou;
    }

    /** Regroupe les relevés par employé et par jour : le premier est l'arrivée, le dernier le départ. */
    public static List<LigneJour> consolider(Collection<Releve> releves) {
        Map<String, List<Releve>> parJour = new LinkedHashMap<>();
        releves.stream()
                .filter(r -> r.employeId() != null && r.instant() != null)
                .sorted(Comparator.comparing(Releve::instant))
                .forEach(r -> parJour.computeIfAbsent(r.employeId() + "|" + r.instant().toLocalDate(),
                        k -> new ArrayList<>()).add(r));
        List<LigneJour> lignes = new ArrayList<>();
        for (List<Releve> rs : parJour.values()) {
            Releve premier = rs.get(0);
            Releve dernier = rs.get(rs.size() - 1);
            lignes.add(new LigneJour(premier.employeId(), premier.instant().toLocalDate(),
                    premier.instant().toLocalTime(),
                    rs.size() > 1 ? dernier.instant().toLocalTime() : null));
        }
        return lignes;
    }

    /**
     * Enregistre les lignes du jour. remplacer = true (import, correction) : les heures reçues
     * remplacent celles du jour ; false (pointeuse) : on garde la plus tôt et la plus tard.
     * Refuse tout si un mois concerné est clôturé.
     */
    public Bilan enregistrer(List<LigneJour> lignes, Source source, boolean remplacer, UUID auteur) {
        for (LigneJour l : lignes) {
            YearMonth m = YearMonth.from(l.date());
            verrou.verifierOuvert(m.atDay(1), m.atEndOfMonth(), "enregistrement d'un pointage");
        }
        int crees = 0;
        int misAJour = 0;
        String arrivee = remplacer ? "excluded.heure_arrivee" : "least(pointages.heure_arrivee, excluded.heure_arrivee)";
        String depart = remplacer ? "excluded.heure_depart" : "greatest(pointages.heure_depart, excluded.heure_depart)";
        for (LigneJour l : lignes) {
            jakarta.persistence.Query q = em.createNativeQuery(
                    "insert into pointages (employe_id, date, heure_arrivee, heure_depart, source, created_by) "
                    + "values (:e, :d, " + (l.arrivee() == null ? "null" : "cast(:a as time)") + ", "
                    + (l.depart() == null ? "null" : "cast(:p as time)") + ", :s, :u) "
                    + "on conflict (employe_id, date) do update set heure_arrivee = " + arrivee
                    + ", heure_depart = " + depart + ", source = excluded.source, updated_at = now(), updated_by = :u "
                    + "returning (xmax = 0)")
                    .setParameter("e", l.employeId())
                    .setParameter("d", l.date())
                    .setParameter("s", source.name())
                    .setParameter("u", auteur);
            if (l.arrivee() != null) {
                q.setParameter("a", l.arrivee().toString());
            }
            if (l.depart() != null) {
                q.setParameter("p", l.depart().toString());
            }
            Object cree = q.getSingleResult();
            if (Boolean.TRUE.equals(cree)) {
                crees++;
            } else {
                misAJour++;
            }
        }
        return new Bilan(crees, misAJour);
    }
}
