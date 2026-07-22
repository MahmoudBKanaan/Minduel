CREATE TABLE minduel.question_version (
    id uuid PRIMARY KEY,
    question_id uuid NOT NULL,
    version int NOT NULL,
    language char(2) NOT NULL,
    lifecycle varchar(20) NOT NULL,
    difficulty varchar(20) NOT NULL,
    safety_class varchar(30) NOT NULL,
    scoring_guidance text NOT NULL,
    source_ref varchar(255) NOT NULL,
    licence_ref varchar(255) NOT NULL,
    content_hash char(64) NOT NULL,
    author_id uuid NOT NULL,
    approver_id uuid NULL,
    activated_at timestamptz NULL,
    CONSTRAINT fk_question_version_question
        FOREIGN KEY (question_id) REFERENCES minduel.question (id) ON DELETE RESTRICT,
    CONSTRAINT fk_question_version_author
        FOREIGN KEY (author_id) REFERENCES minduel.account (id) ON DELETE RESTRICT,
    CONSTRAINT fk_question_version_approver
        FOREIGN KEY (approver_id) REFERENCES minduel.account (id) ON DELETE RESTRICT,
    CONSTRAINT uq_question_version_identity UNIQUE (question_id, version, language),
    CONSTRAINT ck_question_version_version_positive CHECK (version > 0),
    CONSTRAINT ck_question_version_language CHECK (language IN ('en', 'ar')),
    CONSTRAINT ck_question_version_lifecycle
        CHECK (lifecycle IN ('DRAFT', 'APPROVED', 'ACTIVE', 'RETIRED')),
    CONSTRAINT ck_question_version_difficulty_not_blank CHECK (length(btrim(difficulty)) > 0),
    CONSTRAINT ck_question_version_safety_class_not_blank CHECK (length(btrim(safety_class)) > 0),
    CONSTRAINT ck_question_version_scoring_guidance_not_blank
        CHECK (length(btrim(scoring_guidance)) > 0),
    CONSTRAINT ck_question_version_source_ref_not_blank CHECK (length(btrim(source_ref)) > 0),
    CONSTRAINT ck_question_version_licence_ref_not_blank CHECK (length(btrim(licence_ref)) > 0),
    CONSTRAINT ck_question_version_content_hash_sha256 CHECK (content_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_question_version_author_approver_separation
        CHECK (approver_id IS NULL OR author_id <> approver_id),
    CONSTRAINT ck_question_version_active_approval
        CHECK (lifecycle <> 'ACTIVE' OR (approver_id IS NOT NULL AND activated_at IS NOT NULL))
);

CREATE INDEX idx_question_version_lifecycle_language
    ON minduel.question_version (lifecycle, language, activated_at DESC);

COMMENT ON TABLE minduel.question_version IS
    'Governed language-specific question prompt and scoring guidance with separated approval.';
