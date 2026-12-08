-- ALUM-273 : CV importé en PDF joint à une candidature (fichier d'alumni-student-company-service, cv_files.id).
-- Exclusif avec cv_id (version du CV de la plateforme) ; aucun des deux n'est obligatoire.
ALTER TABLE applications ADD COLUMN cv_file_id UUID;
