-- ALUM-271 : l'étudiant choisit d'afficher ou non le téléphone de son compte sur son CV (affiché par défaut).
ALTER TABLE student_cvs ADD COLUMN show_phone BOOLEAN NOT NULL DEFAULT TRUE;
