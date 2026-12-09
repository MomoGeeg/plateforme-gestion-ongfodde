package ong.fodde.modules.rh.service;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * Effectif du jour, calcul unique partagé par l'accueil RAF, la page Employés et la page Congés :
 * actifs = fiches au statut ACTIF ; en congé = actifs couverts ce jour par un congé approuvé ;
 * en poste = actifs moins en congé.
 */
@Component
public class EffectifRH {

    @PersistenceContext
    private EntityManager em;

    public record Effectif(int actifs, int enPoste, int enConge) {
    }

    @Transactional(readOnly = true)
    public int actifs() {
        return ((Number) em.createNativeQuery(
                "select count(*) from employes where is_deleted = false and cast(statut as text) = 'ACTIF'")
                .getSingleResult()).intValue();
    }

    /** Employés actifs en congé ce jour, avec la date de fin de leur congé (la plus tardive). */
    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public Map<UUID, LocalDate> enConge(LocalDate jour) {
        List<Object[]> lignes = em.createNativeQuery(
                "select dc.employe_id, max(dc.date_fin) from demandes_conge dc join employes e on e.id = dc.employe_id "
                + "where dc.is_deleted = false and e.is_deleted = false and cast(e.statut as text) = 'ACTIF' "
                + "and cast(dc.statut as text) = 'APPROUVE' and :jour between dc.date_debut and dc.date_fin "
                + "group by dc.employe_id")
                .setParameter("jour", jour).getResultList();
        Map<UUID, LocalDate> map = new LinkedHashMap<>();
        for (Object[] l : lignes) {
            map.put(RhSql.uuid(l[0]), RhSql.jour(l[1]));
        }
        return map;
    }

    @Transactional(readOnly = true)
    public Effectif effectif(LocalDate jour) {
        int actifs = actifs();
        int enConge = enConge(jour).size();
        return new Effectif(actifs, actifs - enConge, enConge);
    }
}
