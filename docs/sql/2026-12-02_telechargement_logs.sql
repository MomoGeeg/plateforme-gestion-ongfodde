-- Journal des téléchargements de documents (trace d'accès, sans clé étrangère).
-- Sans cette table, chaque téléchargement échouait : le journal est écrit avant l'envoi du fichier.
CREATE TABLE IF NOT EXISTS telechargement_logs (
  id UUID DEFAULT gen_random_uuid() PRIMARY KEY,
  document_id UUID NOT NULL,
  user_id UUID NOT NULL,
  date_tel TIMESTAMP DEFAULT NOW(),
  ip_address VARCHAR(64)
);
CREATE INDEX IF NOT EXISTS idx_telechargement_logs_document ON telechargement_logs (document_id);
