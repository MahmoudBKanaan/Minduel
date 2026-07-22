-- Authoritative progression title catalogue (KB Appendix B / BR-035).
-- Display labels are seed data; title_index on participant_progression remains derived.

CREATE TABLE minduel.progression_title (
    title_index smallint PRIMARY KEY,
    stable_key varchar(40) NOT NULL,
    experience_min numeric(7, 2) NOT NULL,
    experience_max numeric(7, 2) NOT NULL,
    english_label varchar(80) NOT NULL,
    arabic_label varchar(80) NOT NULL,
    localisation_key_en varchar(100) NOT NULL,
    localisation_key_ar varchar(100) NOT NULL,
    arabic_copy_status varchar(40) NOT NULL DEFAULT 'PENDING_PROFESSIONAL_REVIEW',
    CONSTRAINT uq_progression_title_stable_key UNIQUE (stable_key),
    CONSTRAINT uq_progression_title_loc_en UNIQUE (localisation_key_en),
    CONSTRAINT uq_progression_title_loc_ar UNIQUE (localisation_key_ar),
    CONSTRAINT ck_progression_title_index CHECK (title_index BETWEEN 0 AND 9),
    CONSTRAINT ck_progression_title_range CHECK (
        experience_min >= 0
        AND experience_max <= 1000
        AND experience_min <= experience_max
    ),
    CONSTRAINT ck_progression_title_stable_key CHECK (
        length(btrim(stable_key)) BETWEEN 1 AND 40
        AND stable_key = upper(stable_key)
    ),
    CONSTRAINT ck_progression_title_english CHECK (length(btrim(english_label)) BETWEEN 1 AND 80),
    CONSTRAINT ck_progression_title_arabic CHECK (length(btrim(arabic_label)) BETWEEN 1 AND 80),
    CONSTRAINT ck_progression_title_loc_en CHECK (length(btrim(localisation_key_en)) BETWEEN 1 AND 100),
    CONSTRAINT ck_progression_title_loc_ar CHECK (length(btrim(localisation_key_ar)) BETWEEN 1 AND 100),
    CONSTRAINT ck_progression_title_arabic_status CHECK (
        arabic_copy_status IN ('PENDING_PROFESSIONAL_REVIEW', 'PROFESSIONALLY_REVIEWED')
    )
);

CREATE INDEX idx_progression_title_experience_range
    ON minduel.progression_title (experience_min, experience_max);

COMMENT ON TABLE minduel.progression_title IS
    'Seeded progression title bands. Arabic labels marked PENDING_PROFESSIONAL_REVIEW until launch review (KB Appendix B).';
