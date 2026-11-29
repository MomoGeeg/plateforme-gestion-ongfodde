package ong.fodde.modules.acquisitions.entity;

public enum StatutAcquisition {
    EN_ATTENTE,   // Demandée, attend la validation du RP et du RAF (les deux, dans le même temps)
    APPROUVEE,    // Validée par le RP et le RAF, prête pour le bon de commande
    BON_COMMANDE, // Bon de commande établi par le comptable, attend le RAF et le Directeur exécutif
    CONFORME,     // Bon vérifié : l'achat décaissé correspond à l'acquisition
    REJETEE       // Rejetée (motif obligatoire)
}
