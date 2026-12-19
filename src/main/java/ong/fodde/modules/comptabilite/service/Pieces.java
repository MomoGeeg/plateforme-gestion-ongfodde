package ong.fodde.modules.comptabilite.service;

import java.io.IOException;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import ong.fodde.modules.ged.service.StockageFichierService;
import ong.fodde.shared.exception.BusinessException;

/** Dépôt des pièces de l'espace Comptabilité (décharges, avis de virement, offres, bons de livraison). */
@Component
public class Pieces {

    /** Chemin et nom d'origine d'une pièce déposée. */
    public record Depot(String chemin, String nom) {
    }

    private static final long TAILLE_MAX = 10L * 1024 * 1024;
    private static final Map<String, String> TYPES = Map.of(
            "pdf", "application/pdf", "jpg", "image/jpeg", "jpeg", "image/jpeg", "png", "image/png");

    private final StockageFichierService stockage;

    public Pieces(StockageFichierService stockage) {
        this.stockage = stockage;
    }

    /** Dépose le fichier sous comptabilite/{dossier}/ ; null si aucun fichier n'est joint. */
    public Depot deposer(String dossier, MultipartFile fichier) {
        if (fichier == null || fichier.isEmpty()) {
            return null;
        }
        if (fichier.getSize() > TAILLE_MAX) {
            throw new BusinessException("Fichier trop volumineux (10 Mo maximum)");
        }
        String nom = fichier.getOriginalFilename() == null ? "piece" : fichier.getOriginalFilename();
        int point = nom.lastIndexOf('.');
        String ext = point < 0 ? "" : nom.substring(point + 1).toLowerCase(Locale.ROOT);
        if (!TYPES.containsKey(ext)) {
            throw new BusinessException("Format non accepté : PDF, JPG ou PNG uniquement");
        }
        String chemin = "comptabilite/" + dossier + "/" + UUID.randomUUID() + "." + ext;
        try {
            stockage.deposer(chemin, fichier.getBytes(), TYPES.get(ext));
        } catch (IOException e) {
            throw new BusinessException("Lecture du fichier impossible");
        }
        String propre = nom.replaceAll("[\\\\/:*?\"<>|]", "_");
        return new Depot(chemin, propre.length() > 200 ? propre.substring(0, 200) : propre);
    }

    /** Dépôt d'un fichier produit par la plateforme (export Sage). */
    public void deposer(String chemin, byte[] contenu, String type) {
        stockage.deposer(chemin, contenu, type);
    }

    public byte[] lire(String chemin) {
        return stockage.lire(chemin);
    }

    public static String type(String chemin) {
        int point = chemin == null ? -1 : chemin.lastIndexOf('.');
        return point < 0 ? "application/octet-stream"
                : TYPES.getOrDefault(chemin.substring(point + 1).toLowerCase(Locale.ROOT), "application/octet-stream");
    }
}
