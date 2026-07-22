CREATE TABLE minduel.assessment_version (
    id uuid PRIMARY KEY,
    semantic_version varchar(30) NOT NULL,
    lifecycle varchar(20) NOT NULL,
    expected_items int NOT NULL,
    algorithm_version varchar(40) NOT NULL,
    content_hash char(64) NOT NULL,
    approved_by uuid NULL,
    published_at timestamptz NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_assessment_version_approver
        FOREIGN KEY (approved_by) REFERENCES minduel.account (id) ON DELETE RESTRICT,
    CONSTRAINT uq_assessment_version_semantic_version UNIQUE (semantic_version),
    CONSTRAINT ck_assessment_version_semantic_version_not_blank
        CHECK (length(btrim(semantic_version)) > 0),
    CONSTRAINT ck_assessment_version_lifecycle
        CHECK (lifecycle IN ('DRAFT', 'IN_REVIEW', 'APPROVED', 'ACTIVE', 'SUSPENDED', 'RETIRED')),
    CONSTRAINT ck_assessment_version_expected_items_positive CHECK (expected_items > 0),
    CONSTRAINT ck_assessment_version_active_item_count
        CHECK (lifecycle <> 'ACTIVE' OR expected_items = 100),
    CONSTRAINT ck_assessment_version_algorithm_not_blank
        CHECK (length(btrim(algorithm_version)) > 0),
    CONSTRAINT ck_assessment_version_content_hash_sha256
        CHECK (content_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_assessment_version_active_approval
        CHECK (lifecycle <> 'ACTIVE' OR (approved_by IS NOT NULL AND published_at IS NOT NULL)),
    CONSTRAINT ck_assessment_version_publication_after_creation
        CHECK (published_at IS NULL OR published_at >= created_at)
);

CREATE INDEX idx_assessment_version_lifecycle
    ON minduel.assessment_version (lifecycle, published_at DESC);

COMMENT ON TABLE minduel.assessment_version IS
    'Versioned 100-item assessment catalogue; activation is governed and does not constitute diagnosis.';
