CREATE TABLE minduel.competition_version (
    id uuid PRIMARY KEY,
    competition_id uuid NOT NULL,
    version int NOT NULL,
    language char(2) NOT NULL,
    lifecycle varchar(20) NOT NULL,
    difficulty varchar(20) NOT NULL,
    duration_minutes int NOT NULL,
    safety_class varchar(30) NOT NULL,
    content_hash char(64) NOT NULL,
    author_id uuid NOT NULL,
    approver_id uuid NULL,
    activated_at timestamptz NULL,
    CONSTRAINT fk_competition_version_competition
        FOREIGN KEY (competition_id) REFERENCES minduel.competition (id) ON DELETE RESTRICT,
    CONSTRAINT fk_competition_version_author
        FOREIGN KEY (author_id) REFERENCES minduel.account (id) ON DELETE RESTRICT,
    CONSTRAINT fk_competition_version_approver
        FOREIGN KEY (approver_id) REFERENCES minduel.account (id) ON DELETE RESTRICT,
    CONSTRAINT uq_competition_version_identity
        UNIQUE (competition_id, version, language),
    CONSTRAINT ck_competition_version_version_positive CHECK (version > 0),
    CONSTRAINT ck_competition_version_language CHECK (language IN ('en', 'ar')),
    CONSTRAINT ck_competition_version_lifecycle
        CHECK (lifecycle IN ('DRAFT', 'APPROVED', 'ACTIVE', 'RETIRED')),
    CONSTRAINT ck_competition_version_difficulty_not_blank CHECK (length(btrim(difficulty)) > 0),
    CONSTRAINT ck_competition_version_duration_positive CHECK (duration_minutes > 0),
    CONSTRAINT ck_competition_version_safety_class_not_blank CHECK (length(btrim(safety_class)) > 0),
    CONSTRAINT ck_competition_version_content_hash_sha256 CHECK (content_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_competition_version_author_approver_separation
        CHECK (approver_id IS NULL OR author_id <> approver_id),
    CONSTRAINT ck_competition_version_active_approval
        CHECK (lifecycle <> 'ACTIVE' OR (approver_id IS NOT NULL AND activated_at IS NOT NULL))
);

CREATE INDEX idx_competition_version_lifecycle_language
    ON minduel.competition_version (lifecycle, language, activated_at DESC);

COMMENT ON TABLE minduel.competition_version IS
    'Governed language-specific competition release; author and approver duties are separated.';
