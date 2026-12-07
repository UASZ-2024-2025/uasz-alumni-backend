-- ALUM-271 : dernier envoi de l'email « un compte existe déjà avec cette adresse ».
-- Limite les envois quand quelqu'un s'inscrit en boucle avec l'adresse d'un autre.
ALTER TABLE users ADD COLUMN account_exists_mail_at TIMESTAMPTZ;
