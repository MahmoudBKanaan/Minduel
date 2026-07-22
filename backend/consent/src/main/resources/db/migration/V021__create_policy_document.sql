CREATE TABLE minduel.policy_document (
    id uuid PRIMARY KEY,
    policy_type varchar(40) NOT NULL,
    version varchar(40) NOT NULL,
    lifecycle varchar(20) NOT NULL,
    published_at timestamptz NULL,
    effective_at timestamptz NULL,
    content_hash char(64) NOT NULL,
    created_by uuid NOT NULL,
    approved_by uuid NULL,
    CONSTRAINT fk_policy_document_creator
        FOREIGN KEY (created_by) REFERENCES minduel.account (id) ON DELETE RESTRICT,
    CONSTRAINT fk_policy_document_approver
        FOREIGN KEY (approved_by) REFERENCES minduel.account (id) ON DELETE RESTRICT,
    CONSTRAINT uq_policy_document_type_version UNIQUE (policy_type, version),
    CONSTRAINT ck_policy_document_author_approver_separation
        CHECK (approved_by IS NULL OR created_by <> approved_by),
    CONSTRAINT ck_policy_document_type_not_blank CHECK (length(btrim(policy_type)) > 0),
    CONSTRAINT ck_policy_document_version_not_blank CHECK (length(btrim(version)) > 0),
    CONSTRAINT ck_policy_document_lifecycle CHECK (
        lifecycle IN ('DRAFT', 'APPROVED', 'PUBLISHED', 'SUPERSEDED', 'RETIRED')
    ),
    CONSTRAINT ck_policy_document_content_hash_sha256 CHECK (content_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_policy_document_publication_order CHECK (
        effective_at IS NULL OR published_at IS NULL OR effective_at >= published_at
    ),
    CONSTRAINT ck_policy_document_approval_required CHECK (
        lifecycle = 'DRAFT' OR approved_by IS NOT NULL
    )
);

CREATE INDEX idx_policy_document_lifecycle_effective
    ON minduel.policy_document (lifecycle, effective_at DESC);
