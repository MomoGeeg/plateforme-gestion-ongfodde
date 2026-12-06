package ong.fodde.modules.projets.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ong.fodde.modules.projets.dto.ProgrammePilotageDtos.FinancementBailleur;
import ong.fodde.modules.projets.dto.ProgrammePilotageDtos.MoisAvancement;
import ong.fodde.modules.projets.dto.ProgrammePilotageDtos.PilotageResponse;
import ong.fodde.modules.projets.dto.ProgrammePilotageDtos.RapportBailleurResponse;
import ong.fodde.modules.projets.dto.ProgrammePilotageDtos.ResultatObjectif;
import ong.fodde.modules.projets.dto.ProgrammePilotageDtos.TrancheResponse;
import ong.fodde.modules.projets.entity.Bailleur;
import ong.fodde.modules.projets.entity.Programme;
import ong.fodde.modules.projets.entity.ProgrammeAvancement;
import ong.fodde.modules.projets.entity.ProgrammeObjectif;
import ong.fodde.modules.projets.entity.ProgrammeRapportBailleur;
import ong.fodde.modules.projets.entity.ProgrammeResultat;
import ong.fodde.modules.projets.entity.ProgrammeTranche;
import ong.fodde.modules.projets.repository.BailleurRepository;
import ong.fodde.modules.projets.repository.ProgrammeAvancementRepository;
import ong.fodde.modules.projets.repository.ProgrammeRapportBailleurRepository;
import ong.fodde.modules.projets.repository.ProgrammeRepository;
import ong.fodde.modules.projets.repository.ProgrammeResultatRepository;
import ong.fodde.modules.projets.repository.ProgrammeTrancheRepository;
import ong.fodde.shared.exception.ResourceNotFoundException;

/** Données de la fiche de pilotage d'un programme, lues depuis les tables de suivi du programme. */
@Service
@Transactional(readOnly = true)
public class ProgrammePilotageService {

    /** Échéance « proche » : rapports et tranches dans les 30 jours à venir. */
    private static final int JOURS_ALERTE = 30;
    private static final DateTimeFormatter FORMAT_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ProgrammeRepository programmes;
    private final ProgrammeAvancementRepository avancements;
    private final ProgrammeResultatRepository resultats;
    private final ProgrammeTrancheRepository tranches;
    private final ProgrammeRapportBailleurRepository rapports;
    private final BailleurRepository bailleurs;

    public ProgrammePilotageService(ProgrammeRepository programmes, ProgrammeAvancementRepository avancements,
                                    ProgrammeResultatRepository resultats, ProgrammeTrancheRepository tranches,
                                    ProgrammeRapportBailleurRepository rapports, BailleurRepository bailleurs) {
        this.programmes = programmes;
        this.avancements = avancements;
        this.resultats = resultats;
        this.tranches = tranches;
        this.rapports = rapports;
        this.bailleurs = bailleurs;
    }

    public PilotageResponse pilotage(UUID programmeId) {
        Programme programme = programmes.findById(programmeId)
                .orElseThrow(() -> new ResourceNotFoundException("Programme non trouvé : " + programmeId));
        Map<UUID, String> noms = nomsDesBailleurs();
        LocalDate aujourdhui = LocalDate.now();
        LocalDate limite = aujourdhui.plusDays(JOURS_ALERTE);

        List<MoisAvancement> mois = avancements.findByProgrammeId(programmeId).stream()
                .sorted(Comparator.comparing(ProgrammeAvancement::getMois))
                .map(a -> new MoisAvancement(a.getMois(), a.getAvancementReel(), a.getAvancementAttendu()))
                .toList();

        List<ResultatObjectif> lignesResultats = resultats.findByProgrammeId(programmeId).stream()
                .sorted(Comparator.comparing(ProgrammeResultat::getObjectifOrdre))
                .map(r -> new ResultatObjectif(r.getObjectifOrdre(), libelleObjectif(programme, r.getObjectifOrdre()),
                        r.getLibelle(), r.getUnite(), r.getCible(), r.getAtteint(), r.isVerifieSe()))
                .toList();

        // Financements : conventions des projets du programme, regroupées par bailleur.
        Map<UUID, BigDecimal> parBailleur = new java.util.LinkedHashMap<>();
        for (Object[] r : programmes.conventionsDesProjets(programmeId)) {
            UUID bailleurId = r[1] == null ? null : (r[1] instanceof UUID u ? u : UUID.fromString(r[1].toString()));
            BigDecimal m = r[3] == null ? BigDecimal.ZERO : new BigDecimal(r[3].toString());
            parBailleur.merge(bailleurId, m, BigDecimal::add);
        }
        List<FinancementBailleur> financements = new ArrayList<>();
        for (Map.Entry<UUID, BigDecimal> e : parBailleur.entrySet()) {
            BigDecimal depense = programmes.depenseValideeDuBailleur(programmeId, e.getKey());
            financements.add(new FinancementBailleur(e.getKey(), noms.get(e.getKey()), e.getValue(), depense));
        }

        List<TrancheResponse> lignesTranches = tranches.findByProgrammeId(programmeId).stream()
                .sorted(Comparator.comparing(ProgrammeTranche::getDatePrevue))
                .map(t -> new TrancheResponse(t.getBailleurId(), noms.get(t.getBailleurId()), t.getNumero(),
                        t.getMontant(), t.getDatePrevue(), t.isRecue()))
                .toList();

        List<RapportBailleurResponse> lignesRapports = rapports.findByProgrammeId(programmeId).stream()
                .sorted(Comparator.comparing(ProgrammeRapportBailleur::getEcheance))
                .map(r -> new RapportBailleurResponse(r.getId(), r.getBailleurId(), noms.get(r.getBailleurId()),
                        r.getLibelle(), r.getEcheance(), r.getStatut()))
                .toList();

        List<String> aTraiter = new ArrayList<>();
        for (RapportBailleurResponse r : lignesRapports) {
            if ("A_PRODUIRE".equals(r.statut()) && !r.echeance().isAfter(limite)) {
                aTraiter.add("Rapport à produire : " + r.libelle() + " (" + r.bailleur() + "), échéance "
                        + r.echeance().format(FORMAT_DATE));
            }
        }
        for (TrancheResponse t : lignesTranches) {
            if (!t.recue() && !t.datePrevue().isAfter(limite)) {
                aTraiter.add("Tranche " + t.numero() + " attendue : " + t.bailleur() + ", "
                        + t.montant().toBigInteger() + " F CFA prévus le " + t.datePrevue().format(FORMAT_DATE));
            }
        }

        return new PilotageResponse(mois, lignesResultats, financements, lignesTranches, lignesRapports, aTraiter);
    }

    private Map<UUID, String> nomsDesBailleurs() {
        Map<UUID, String> noms = new HashMap<>();
        for (Bailleur b : bailleurs.findAll()) {
            noms.put(b.getId(), b.getNom());
        }
        return noms;
    }

    private String libelleObjectif(Programme programme, Integer ordre) {
        return programme.getObjectifs().stream()
                .filter(o -> o.getOrdre() != null && o.getOrdre().equals(ordre))
                .findFirst()
                .map(ProgrammeObjectif::getLibelle)
                .orElse("OS" + ordre);
    }
}
