package ong.fodde.modules.rh.service;

import static ong.fodde.modules.rh.service.RhSql.instant;
import static ong.fodde.modules.rh.service.RhSql.texte;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import ong.fodde.modules.auth.entity.User;
import ong.fodde.modules.rh.dto.PresenceDtos.Apercu;
import ong.fodde.modules.rh.dto.PresenceDtos.Cloture;
import ong.fodde.modules.rh.dto.PresenceDtos.Correction;
import ong.fodde.modules.rh.dto.PresenceDtos.EmployePresence;
import ong.fodde.modules.rh.dto.PresenceDtos.Evenement;
import ong.fodde.modules.rh.dto.PresenceDtos.FichePresence;
import ong.fodde.modules.rh.dto.PresenceDtos.JourCalendrier;
import ong.fodde.modules.rh.dto.PresenceDtos.LigneErreur;
import ong.fodde.modules.rh.dto.PresenceDtos.LigneFichier;
import ong.fodde.modules.rh.dto.PresenceDtos.LigneJour;
import ong.fodde.modules.rh.dto.PresenceDtos.LigneMois;
import ong.fodde.modules.rh.dto.PresenceDtos.LigneValide;
import ong.fodde.modules.rh.dto.PresenceDtos.ListeJour;
import ong.fodde.modules.rh.dto.PresenceDtos.RecapMois;
import ong.fodde.modules.rh.dto.PresenceDtos.ResultatImport;
import ong.fodde.modules.rh.dto.PresenceDtos.Seuils;
import ong.fodde.modules.rh.dto.PresenceDtos.StatutPresence;
import ong.fodde.modules.rh.dto.PresenceDtos.Suivi;
import ong.fodde.modules.rh.service.PresenceCalcul.Fiche;
import ong.fodde.modules.rh.service.PresenceCalcul.Journee;
import ong.fodde.modules.rh.service.PresenceCalcul.Periode;
import ong.fodde.modules.rh.service.ReleveHoraireService.Releve;
import ong.fodde.modules.rh.service.ReleveHoraireService.Source;
import ong.fodde.shared.exception.BusinessException;
import ong.fodde.shared.exception.ResourceNotFoundException;

/**
 * Présences de la RAF : liste du jour, récapitulatif du mois (avec clôture), fiche de l'employé,
 * import de fichier (matricule, date, arrivée, départ) avec aperçu, correction ponctuelle.
 */
@Service
@Transactional(readOnly = true)
public class PresencesService {

    @PersistenceContext
    private EntityManager em;

    private final PresenceCalcul calcul;
    private final VerrouPresences verrou;
    private final ReleveHoraireService releves;

    public PresencesService(PresenceCalcul calcul, VerrouPresences verrou, ReleveHoraireService releves) {
        this.calcul = calcul;
        this.verrou = verrou;
        this.releves = releves;
    }

    // ── Liste du jour ────────────────────────────────────────────────────

    public ListeJour jour(LocalDate date, LocalDate aujourdhui) {
        if (date.isAfter(aujourdhui)) {
            throw new BusinessException("La liste de présence d'un jour à venir n'existe pas encore.");
        }
        Periode p = calcul.calculer(date, date, aujourdhui, null);
        boolean ouvre = p.ouvres().contains(date);
        String nonOuvre = ouvre ? null : p.feries().getOrDefault(date, "Week-end");
        List<LigneJour> lignes = new ArrayList<>();
        for (Fiche f : p.fiches()) {
            Journee j = p.de(f.employe().id()).get(date);
            if (j == null) {
                lignes.add(new LigneJour(f.employe(), null, null, null, null, ouvre ? "Pas encore embauché" : nonOuvre));
            } else {
                lignes.add(new LigneJour(f.employe(), j.arrivee(), j.depart(), j.ecartMin(), j.statut(), j.motif()));
            }
        }
        return new ListeJour(date, ouvre, nonOuvre, p.parametres().horaires(), lignes);
    }

    // ── Récapitulatif du mois ────────────────────────────────────────────

    /** Compteurs d'un employé sur la période. */
    record Compteurs(int aLHeure, int enRetard, int absent, int justifie, int minutesRetard, int retardsJustifies) {
        int presents() {
            return aLHeure + enRetard;
        }

        /** Suivi : un retard justifié reste dans la ponctualité mais ne compte plus pour le seuil. */
        Suivi suivi(Seuils s) {
            return PresenceCalcul.suivi(enRetard - retardsJustifies, absent, presents(), s);
        }

        Integer retardMoyen() {
            return enRetard == 0 ? null : (int) Math.round((double) minutesRetard / enRetard);
        }
    }

    static Compteurs compter(Iterable<Journee> journees) {
        int h = 0;
        int r = 0;
        int a = 0;
        int j = 0;
        int minutes = 0;
        int rj = 0;
        for (Journee x : journees) {
            if (x.retardJustifie()) {
                rj++;
            }
            switch (x.statut()) {
                case A_L_HEURE -> h++;
                case EN_RETARD -> {
                    r++;
                    minutes += x.ecartMin() == null ? 0 : x.ecartMin();
                }
                case ABSENT -> a++;
                case JUSTIFIE -> j++;
            }
        }
        return new Compteurs(h, r, a, j, minutes, rj);
    }

    /** Ponctualité de toute l'ONG sur la période : jours à l'heure / jours présents. */
    static Integer moyenne(Periode p) {
        int h = 0;
        int r = 0;
        for (Map<LocalDate, Journee> m : p.journees().values()) {
            Compteurs c = compter(m.values());
            h += c.aLHeure();
            r += c.enRetard();
        }
        return PresenceCalcul.ponctualite(h, r);
    }

    public RecapMois mois(YearMonth mois, LocalDate aujourdhui) {
        verifierPasAVenir(mois, aujourdhui);
        Periode p = calcul.calculer(mois.atDay(1), mois.atEndOfMonth(), aujourdhui, null);
        List<LigneMois> lignes = new ArrayList<>();
        for (Fiche f : p.fiches()) {
            Compteurs c = compter(p.de(f.employe().id()).values());
            lignes.add(new LigneMois(f.employe(), c.aLHeure(), c.enRetard(), c.absent(), c.justifie(),
                    PresenceCalcul.ponctualite(c.aLHeure(), c.enRetard()), c.retardMoyen(),
                    c.suivi(p.parametres().seuils())));
        }
        Cloture cloture = cloture(mois);
        boolean cloturable = cloture == null && mois.isBefore(YearMonth.from(aujourdhui));
        return new RecapMois(mois.toString(), calcul.joursOuvres(mois.atDay(1), mois.atEndOfMonth()), cloture,
                cloturable, moyenne(p), p.parametres().seuils(), lignes);
    }

    // ── Fiche de l'employé ───────────────────────────────────────────────

    public FichePresence fiche(UUID employeId, YearMonth mois, LocalDate aujourdhui) {
        return fiche(employeId, mois, aujourdhui, false);
    }

    /** Fiche de la personne connectée (Ma présence) : elle peut y déposer ses justificatifs. */
    public FichePresence maFiche(User user, YearMonth mois, LocalDate aujourdhui) {
        UUID employeId = calcul.fiches(null).stream()
                .filter(f -> user.getId().equals(f.userId()))
                .map(f -> f.employe().id())
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Aucune fiche employé active n'est reliée à votre compte."));
        return fiche(employeId, mois, aujourdhui, true);
    }

    private FichePresence fiche(UUID employeId, YearMonth mois, LocalDate aujourdhui, boolean pourLuiMeme) {
        verifierPasAVenir(mois, aujourdhui);
        LocalDate du = mois.atDay(1);
        LocalDate au = mois.atEndOfMonth();
        Periode tous = calcul.calculer(du, au, aujourdhui, null);
        Fiche f = tous.fiches().stream().filter(x -> x.employe().id().equals(employeId)).findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Employé actif introuvable : " + employeId));
        Map<LocalDate, Journee> journees = tous.de(employeId);
        Compteurs c = compter(journees.values());
        boolean clos = verrou.estClos(mois);

        List<JourCalendrier> calendrier = new ArrayList<>();
        for (LocalDate j = du; !j.isAfter(au); j = j.plusDays(1)) {
            Journee x = journees.get(j);
            boolean ouvre = CalendrierConges.ouvre(j, tous.feries().keySet());
            calendrier.add(new JourCalendrier(j, ouvre, x == null ? null : x.statut(), x == null ? null : x.arrivee()));
        }
        List<Evenement> evenements = journees.values().stream()
                .filter(x -> x.statut() != StatutPresence.A_L_HEURE)
                .map(x -> new Evenement(x.date(), x.arrivee(), x.ecartMin(), x.statut(), x.motif(),
                        x.justifie(), x.justificatif(), pourLuiMeme && !clos && peutDeposer(x)))
                .toList();
        return new FichePresence(f.employe(), mois.toString(), calcul.joursOuvres(du, au), c.aLHeure(),
                c.enRetard(), c.retardMoyen(), c.absent(), c.justifie(),
                PresenceCalcul.ponctualite(c.aLHeure(), c.enRetard()), moyenne(tous),
                c.suivi(tous.parametres().seuils()), tous.parametres().seuils(), calendrier, evenements);
    }

    /** Absence ou retard sans justificatif en attente ni validé. */
    static boolean peutDeposer(Journee x) {
        boolean concerne = x.statut() == StatutPresence.ABSENT || x.statut() == StatutPresence.EN_RETARD;
        return concerne && (x.justificatif() == null || "REFUSE".equals(x.justificatif().statut()));
    }

    private static void verifierPasAVenir(YearMonth mois, LocalDate aujourdhui) {
        if (mois.isAfter(YearMonth.from(aujourdhui))) {
            throw new BusinessException("Le mois " + VerrouPresences.libelle(mois) + " n'a pas commencé.");
        }
    }

    // ── Clôture ──────────────────────────────────────────────────────────

    @SuppressWarnings("unchecked")
    Cloture cloture(YearMonth mois) {
        List<Object[]> l = em.createNativeQuery(
                "select c.date_cloture, trim(coalesce(u.prenom, '') || ' ' || coalesce(u.nom, '')) "
                + "from clotures_presence c left join users u on u.id = c.cloture_par where c.mois = :m")
                .setParameter("m", mois.toString()).getResultList();
        if (l.isEmpty()) {
            return null;
        }
        String par = texte(l.get(0)[1]);
        return new Cloture(instant(l.get(0)[0]), par == null || par.isBlank() ? null : par);
    }

    /** Seule la RAF clôture (contrôle du rôle dans le contrôleur) ; uniquement un mois terminé. */
    @Transactional
    public RecapMois cloturer(YearMonth mois, User user, LocalDate aujourdhui) {
        if (!mois.isBefore(YearMonth.from(aujourdhui))) {
            throw new BusinessException("Seul un mois terminé peut être clôturé.");
        }
        if (verrou.estClos(mois)) {
            throw new BusinessException("Le mois " + VerrouPresences.libelle(mois) + " est déjà clôturé.");
        }
        em.createNativeQuery("insert into clotures_presence (mois, cloture_par, date_cloture) values (:m, :u, :d)")
                .setParameter("m", mois.toString()).setParameter("u", user.getId())
                .setParameter("d", LocalDateTime.now()).executeUpdate();
        return mois(mois, aujourdhui);
    }

    // ── Import et correction ─────────────────────────────────────────────

    private static final DateTimeFormatter JJ_MM_AAAA = DateTimeFormatter.ofPattern("d/M/uuuu", Locale.FRENCH);
    private static final Pattern HEURE = Pattern.compile("^(\\d{1,2})[:hH](\\d{2})(?::(\\d{2}))?$");

    static LocalDate lireDate(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        String t = s.trim();
        try {
            return t.contains("/") ? LocalDate.parse(t, JJ_MM_AAAA) : LocalDate.parse(t.length() > 10 ? t.substring(0, 10) : t);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /** « 8:05 », « 08:05 », « 08h05 », « 08:05:00 » ; vide = null ; invalide = exception. */
    static LocalTime lireHeure(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        Matcher m = HEURE.matcher(s.trim());
        if (!m.matches()) {
            throw new IllegalArgumentException(s);
        }
        int h = Integer.parseInt(m.group(1));
        int min = Integer.parseInt(m.group(2));
        if (h > 23 || min > 59) {
            throw new IllegalArgumentException(s);
        }
        return LocalTime.of(h, min);
    }

    /** Contrôle ligne par ligne, sans rien enregistrer. */
    public Apercu apercu(List<LigneFichier> lignes, LocalDate aujourdhui) {
        Map<String, Fiche> parMatricule = new HashMap<>();
        for (Fiche f : calcul.fiches(null)) {
            if (f.employe().matricule() != null) {
                parMatricule.put(f.employe().matricule().trim().toUpperCase(Locale.ROOT), f);
            }
        }
        Set<String> vus = new HashSet<>();
        Map<YearMonth, Boolean> clos = new HashMap<>();
        Map<String, Boolean> feries = new HashMap<>();
        List<LigneValide> valides = new ArrayList<>();
        List<LigneErreur> erreurs = new ArrayList<>();
        for (LigneFichier l : lignes) {
            String matricule = l.matricule() == null ? "" : l.matricule().trim();
            Fiche f = parMatricule.get(matricule.toUpperCase(Locale.ROOT));
            LocalDate date = lireDate(l.date());
            LocalTime arrivee;
            LocalTime depart;
            String erreur = null;
            try {
                arrivee = lireHeure(l.arrivee());
                depart = lireHeure(l.depart());
            } catch (IllegalArgumentException e) {
                arrivee = null;
                depart = null;
                erreur = "Heure invalide : " + e.getMessage();
            }
            if (matricule.isEmpty()) {
                erreur = "Matricule manquant";
            } else if (f == null) {
                erreur = "Matricule inconnu ou employé sans compte";
            } else if (date == null) {
                erreur = "Date invalide";
            } else if (erreur != null) {
                // heure invalide, déjà renseignée
            } else if (arrivee == null && depart == null) {
                erreur = "Aucune heure";
            } else if (arrivee != null && depart != null && depart.isBefore(arrivee)) {
                erreur = "Départ avant l'arrivée";
            } else if (date.isAfter(aujourdhui)) {
                erreur = "Date à venir";
            } else if (clos.computeIfAbsent(YearMonth.from(date), verrou::estClos)) {
                erreur = "Mois clôturé (" + VerrouPresences.libelle(YearMonth.from(date)) + ")";
            } else if (!ouvre(date, feries)) {
                erreur = "Jour non ouvré (week-end ou férié)";
            } else if (f.embauche() != null && date.isBefore(f.embauche())) {
                erreur = "Date antérieure à l'embauche";
            } else if (!vus.add(f.employe().id() + "|" + date)) {
                erreur = "Doublon dans le fichier (même employé, même date)";
            }
            if (erreur != null) {
                erreurs.add(new LigneErreur(l.ligne(), matricule, l.date(), erreur));
            } else {
                EmployePresence e = f.employe();
                valides.add(new LigneValide(l.ligne(), e.id(), e.matricule(),
                        (PresenceCalcul.nonVide(e.prenom()) + " " + PresenceCalcul.nonVide(e.nom())).trim(),
                        date, arrivee, depart, existe(e.id(), date)));
            }
        }
        return new Apercu(valides, erreurs);
    }

    private boolean ouvre(LocalDate date, Map<String, Boolean> cache) {
        return cache.computeIfAbsent(date.toString(), k -> {
            if (CalendrierConges.weekEnd(date)) {
                return false;
            }
            return em.createNativeQuery("select 1 from jours_feries where jour = :j").setParameter("j", date)
                    .getResultList().isEmpty();
        });
    }

    private boolean existe(UUID employeId, LocalDate date) {
        return !em.createNativeQuery("select 1 from pointages where employe_id = :e and date = :d")
                .setParameter("e", employeId).setParameter("d", date).getResultList().isEmpty();
    }

    /** Enregistre les lignes valides (contrôlées à nouveau) ; les lignes en erreur sont ignorées. */
    @Transactional
    public ResultatImport importer(List<LigneFichier> lignes, User user, LocalDate aujourdhui) {
        Apercu apercu = apercu(lignes, aujourdhui);
        // Lignes avec une arrivée : relevés horaires consolidés (première arrivée, dernier départ),
        // comme le fera la pointeuse. Ligne avec seulement un départ : gardée telle quelle.
        List<Releve> rs = new ArrayList<>();
        List<ReleveHoraireService.LigneJour> jours = new ArrayList<>();
        for (LigneValide v : apercu.valides()) {
            if (v.arrivee() == null) {
                jours.add(new ReleveHoraireService.LigneJour(v.employeId(), v.date(), null, v.depart()));
                continue;
            }
            rs.add(new Releve(v.employeId(), v.date().atTime(v.arrivee())));
            if (v.depart() != null) {
                rs.add(new Releve(v.employeId(), v.date().atTime(v.depart())));
            }
        }
        jours.addAll(ReleveHoraireService.consolider(rs));
        ReleveHoraireService.Bilan bilan = releves.enregistrer(jours, Source.IMPORT, true, user.getId());
        return new ResultatImport(bilan.crees(), bilan.misAJour(), apercu.erreurs().size());
    }

    /** Correction ponctuelle par la RAF (mois ouvert seulement) ; l'ancienne valeur est historisée. */
    @Transactional
    public FichePresence corriger(Correction c, User user, LocalDate aujourdhui) {
        if (c.date().isAfter(aujourdhui)) {
            throw new BusinessException("On ne corrige pas un jour à venir.");
        }
        if (c.arrivee() == null && c.depart() == null) {
            throw new BusinessException("Indiquez au moins une heure.");
        }
        if (c.arrivee() != null && c.depart() != null && c.depart().isBefore(c.arrivee())) {
            throw new BusinessException("L'heure de départ est avant l'heure d'arrivée.");
        }
        boolean actif = !em.createNativeQuery(
                "select 1 from employes where id = :e and is_deleted = false and cast(statut as text) = 'ACTIF'")
                .setParameter("e", c.employeId()).getResultList().isEmpty();
        if (!actif) {
            throw new ResourceNotFoundException("Employé actif introuvable : " + c.employeId());
        }
        releves.enregistrer(List.of(new ReleveHoraireService.LigneJour(c.employeId(), c.date(), c.arrivee(), c.depart())),
                Source.CORRECTION_RAF, true, user.getId());
        return fiche(c.employeId(), YearMonth.from(c.date()), aujourdhui);
    }

    /** Nombre d'absents non justifiés du jour (badge du menu). */
    public int absentsDuJour(LocalDate aujourdhui) {
        Periode p = calcul.calculer(aujourdhui, aujourdhui, aujourdhui, null);
        int n = 0;
        for (Map<LocalDate, Journee> m : p.journees().values()) {
            Journee j = m.get(aujourdhui);
            if (j != null && j.statut() == StatutPresence.ABSENT) {
                n++;
            }
        }
        return n;
    }
}
