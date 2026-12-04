package ong.fodde.modules.projets.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import ong.fodde.modules.projets.dto.ProjetPilotageDtos.BeneficiairesResume;
import ong.fodde.modules.projets.dto.ProjetPilotageDtos.IndicateurPilotage;
import ong.fodde.modules.projets.dto.ProjetPilotageDtos.LigneBudgetPilotage;
import ong.fodde.modules.projets.dto.ProjetPilotageDtos.LocaliteBeneficiaires;
import ong.fodde.modules.projets.dto.ProjetPilotageDtos.MoisAvancement;
import ong.fodde.modules.projets.dto.ProjetPilotageDtos.ProjetPilotageResponse;
import ong.fodde.modules.projets.dto.ProjetPilotageDtos.SousActivitesResume;
import ong.fodde.shared.exception.ResourceNotFoundException;

/** Fiche projet (vue pilotage) : lecture seule des tables du projet. */
@Service
@Transactional(readOnly = true)
public class ProjetPilotageService {

    private final EntityManager em;

    public ProjetPilotageService(EntityManager em) {
        this.em = em;
    }

    @SuppressWarnings("unchecked")
    public ProjetPilotageResponse pilotage(UUID projetId) {
        Object existe = em.createNativeQuery("select 1 from projets where id = :id and is_deleted = false")
                .setParameter("id", projetId).getResultList().stream().findFirst().orElse(null);
        if (existe == null) {
            throw new ResourceNotFoundException("Projet non trouvé : " + projetId);
        }

        List<MoisAvancement> avancement = new ArrayList<>();
        for (Object[] r : (List<Object[]>) em.createNativeQuery(
                "select mois, avancement_reel, avancement_attendu from projet_avancement_mensuel "
                + "where projet_id = :id order by mois")
                .setParameter("id", projetId).getResultList()) {
            avancement.add(new MoisAvancement(jour(r[0]), dec(r[1]), dec(r[2])));
        }

        List<IndicateurPilotage> indicateurs = new ArrayList<>();
        for (Object[] r : (List<Object[]>) em.createNativeQuery(
                "select i.id, i.code, i.libelle, i.unite_mesure, i.valeur_cible, "
                + "(select m.valeur from mesures_projet m where m.indicateur_id = i.id and m.statut = 'VERIFIEE' "
                + "   and m.is_deleted = false order by m.date_mesure desc limit 1) as atteint, "
                + "(select max(m.date_mesure) from mesures_projet m where m.indicateur_id = i.id "
                + "   and m.statut = 'VERIFIEE' and m.is_deleted = false) as derniere "
                + "from indicateurs i where i.projet_id = :id and i.is_deleted = false order by i.code")
                .setParameter("id", projetId).getResultList()) {
            BigDecimal atteint = r[5] == null ? BigDecimal.ZERO : dec(r[5]);
            indicateurs.add(new IndicateurPilotage(uuid(r[0]), (String) r[1], (String) r[2], (String) r[3],
                    dec(r[4]), atteint, r[6] == null ? null : jour(r[6])));
        }

        Object[] act = (Object[]) em.createNativeQuery(
                "select count(*) filter (where parent_id is not null), count(*) filter (where parent_id is not null and statut = 'REALISEE'), "
                + "count(*) filter (where parent_id is not null and statut_validation = 'SOUMISE') "
                + "from activites where projet_id = :id and is_deleted = false")
                .setParameter("id", projetId).getSingleResult();
        SousActivitesResume sousActivites = new SousActivitesResume(num(act[0]), num(act[1]), num(act[2]));

        Object[] ben = (Object[]) em.createNativeQuery(
                "select coalesce(sum(participants), 0), coalesce(sum(participants_femmes), 0) "
                + "from activites where projet_id = :id and is_deleted = false")
                .setParameter("id", projetId).getSingleResult();
        BeneficiairesResume beneficiaires = new BeneficiairesResume(num(ben[0]), num(ben[1]));

        List<LocaliteBeneficiaires> localites = new ArrayList<>();
        for (Object[] r : (List<Object[]>) em.createNativeQuery(
                "select p.id, p.nom, p.type_lieu, coalesce(sum(a.participants), 0), "
                + "coalesce(sum(a.participants_femmes), 0) from perimetres p "
                + "left join activites a on a.perimetre_id = p.id and a.is_deleted = false "
                + "where p.projet_id = :id and p.is_deleted = false group by p.id, p.nom, p.type_lieu order by p.nom")
                .setParameter("id", projetId).getResultList()) {
            localites.add(new LocaliteBeneficiaires(uuid(r[0]), (String) r[1], (String) r[2], num(r[3]), num(r[4])));
        }

        List<LigneBudgetPilotage> budget = new ArrayList<>();
        for (Object[] r : (List<Object[]>) em.createNativeQuery(
                "select l.code, l.intitule, l.montant_prevu, l.montant_engage, l.montant_depense "
                + "from lignes_budgetaires l join allocations_projets a on a.id = l.allocation_projet_id "
                + "where a.projet_id = :id and l.is_deleted = false order by l.code")
                .setParameter("id", projetId).getResultList()) {
            budget.add(new LigneBudgetPilotage((String) r[0], (String) r[1], dec(r[2]),
                    dec(r[3]), dec(r[4])));
        }

        long mesuresEnAttente = num(em.createNativeQuery(
                "select count(*) from mesures_projet where projet_id = :id and statut = 'SAISIE' "
                + "and is_deleted = false")
                .setParameter("id", projetId).getSingleResult());

        return new ProjetPilotageResponse(avancement, indicateurs, sousActivites, beneficiaires, localites,
                budget, mesuresEnAttente);
    }

    private static LocalDate jour(Object o) {
        if (o == null) {
            return null;
        }
        if (o instanceof LocalDate d) {
            return d;
        }
        return LocalDate.parse(o.toString().substring(0, 10));
    }

    private static BigDecimal dec(Object o) {
        if (o == null) {
            return null;
        }
        return o instanceof BigDecimal b ? b : new BigDecimal(o.toString());
    }

    private static UUID uuid(Object o) {
        return o == null ? null : UUID.fromString(o.toString());
    }

    private static long num(Object o) {
        return o == null ? 0L : ((Number) o).longValue();
    }
}
