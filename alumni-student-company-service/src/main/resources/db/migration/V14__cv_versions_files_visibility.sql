-- ALUM-272 : un CV français et un CV anglais par profil, chacun avec son modèle (catalogue propre à la langue).
-- La contrainte d'unicité passe de student_id à (student_id, language).
ALTER TABLE student_cvs DROP CONSTRAINT IF EXISTS student_cvs_student_id_key;
ALTER TABLE student_cvs ADD CONSTRAINT uq_student_cvs_student_language UNIQUE (student_id, language);

-- Informations personnelles facultatives, propres au CV français (jamais reprises dans le CV anglais).
ALTER TABLE student_cvs ADD COLUMN birth_date DATE;
ALTER TABLE student_cvs ADD COLUMN nationality VARCHAR(80);
ALTER TABLE student_cvs ADD COLUMN driving_licence VARCHAR(50);

-- Les CV anglais existants passent sur un modèle anglais (les modèles français leur sont désormais refusés).
UPDATE student_cvs SET template = 'RESUME_CLASSIC'
 WHERE language = 'Anglais' AND template NOT IN ('RESUME_CLASSIC', 'RESUME_MODERN');

-- ALUM-275 : « Je suis inséré » ; le CV (les deux versions) et le CV importé sont cachés aux autres.
ALTER TABLE students ADD COLUMN cv_hidden BOOLEAN NOT NULL DEFAULT FALSE;

-- ALUM-273 : un Alumni a un CV comme un étudiant. Son « profil CV » vit dans students, hors de l'annuaire étudiant.
ALTER TABLE students ADD COLUMN alumni_account BOOLEAN NOT NULL DEFAULT FALSE;

-- ALUM-273 : CV importés au format PDF (5 Mo au plus). Jamais modifiés : une candidature garde le fichier envoyé.
CREATE TABLE cv_files (
    id            UUID                     PRIMARY KEY,
    owner_user_id UUID                     NOT NULL,
    file_name     VARCHAR(255)             NOT NULL,
    size_bytes    BIGINT                   NOT NULL,
    data          BYTEA                    NOT NULL,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_cv_files_owner ON cv_files (owner_user_id, created_at DESC);
