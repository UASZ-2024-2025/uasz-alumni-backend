-- ALUM-323 : profil professionnel des Alumni (en-tête, visibilités, expériences détaillées, sections, fichiers).
ALTER TABLE alumni_profiles ADD COLUMN headline VARCHAR(220);
ALTER TABLE alumni_profiles ADD COLUMN industry VARCHAR(100);
ALTER TABLE alumni_profiles ADD COLUMN location VARCHAR(150);
ALTER TABLE alumni_profiles ADD COLUMN about VARCHAR(2600);
ALTER TABLE alumni_profiles ADD COLUMN banner_theme VARCHAR(20) NOT NULL DEFAULT 'UASZ';
ALTER TABLE alumni_profiles ADD COLUMN profile_visible BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE alumni_profiles ADD COLUMN professional_visible BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE alumni_profiles ADD COLUMN contact_visible BOOLEAN NOT NULL DEFAULT TRUE;

ALTER TABLE work_experiences ADD COLUMN employment_type VARCHAR(20);
ALTER TABLE work_experiences ADD COLUMN location VARCHAR(150);

CREATE TABLE work_experience_skills (
    experience_id UUID        NOT NULL REFERENCES work_experiences (id) ON DELETE CASCADE,
    skill         VARCHAR(60) NOT NULL
);
CREATE INDEX idx_work_experience_skills ON work_experience_skills (experience_id);

-- Une seule table pour les sections à éléments multiples (formation, compétences, projets…).
CREATE TABLE alumni_profile_entries (
    id             UUID                     PRIMARY KEY,
    alumni_id      UUID                     NOT NULL REFERENCES alumni_profiles (id) ON DELETE CASCADE,
    section        VARCHAR(20)              NOT NULL,
    title          VARCHAR(200)             NOT NULL,
    organization   VARCHAR(200),
    subtitle       VARCHAR(150),
    start_date     DATE,
    end_date       DATE,
    description    VARCHAR(2000),
    activities     VARCHAR(1000),
    url            VARCHAR(500),
    repository_url VARCHAR(500),
    credential_id  VARCHAR(100),
    featured       BOOLEAN                  NOT NULL DEFAULT FALSE,
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_profile_entries_alumni ON alumni_profile_entries (alumni_id, section);

CREATE TABLE alumni_profile_entry_tags (
    entry_id UUID        NOT NULL REFERENCES alumni_profile_entries (id) ON DELETE CASCADE,
    tag      VARCHAR(60) NOT NULL
);
CREATE INDEX idx_profile_entry_tags ON alumni_profile_entry_tags (entry_id);

-- Photo, bannière et pièces jointes, en base comme les CV (couverts par la sauvegarde).
CREATE TABLE alumni_profile_files (
    id           UUID                     PRIMARY KEY,
    alumni_id    UUID                     NOT NULL REFERENCES alumni_profiles (id) ON DELETE CASCADE,
    entry_id     UUID                     REFERENCES alumni_profile_entries (id) ON DELETE CASCADE,
    kind         VARCHAR(20)              NOT NULL,
    file_name    VARCHAR(255)             NOT NULL,
    content_type VARCHAR(100)             NOT NULL,
    size_bytes   BIGINT                   NOT NULL,
    data         BYTEA                    NOT NULL,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_profile_files_alumni ON alumni_profile_files (alumni_id, kind);

-- La photo que des Alumni avaient mise sur leur CV devient leur photo de profil.
INSERT INTO alumni_profile_files (id, alumni_id, kind, file_name, content_type, size_bytes, data)
SELECT gen_random_uuid(), a.id, 'PHOTO', 'photo', p.content_type, length(p.data), p.data
  FROM student_cv_photos p
  JOIN students s ON s.id = p.student_id
  JOIN alumni_profiles a ON a.user_id = s.user_id;
