CREATE TABLE minduel.assessment_response_purge_job (
    vector_id uuid PRIMARY KEY,
    account_id uuid NOT NULL,
    assessment_version_id uuid NOT NULL,
    vector_created_at timestamptz NOT NULL,
    purge_at timestamptz NOT NULL,
    completed_at timestamptz NULL,
    CONSTRAINT fk_assessment_response_purge_vector
        FOREIGN KEY (vector_id) REFERENCES minduel.affinity_vector(id) ON DELETE RESTRICT,
    CONSTRAINT fk_assessment_response_purge_account
        FOREIGN KEY (account_id) REFERENCES minduel.account(id) ON DELETE RESTRICT,
    CONSTRAINT fk_assessment_response_purge_version
        FOREIGN KEY (assessment_version_id) REFERENCES minduel.assessment_version(id) ON DELETE RESTRICT,
    CONSTRAINT ck_assessment_response_purge_order
        CHECK (purge_at >= vector_created_at),
    CONSTRAINT ck_assessment_response_purge_completion
        CHECK (completed_at IS NULL OR completed_at >= vector_created_at)
);

CREATE INDEX idx_assessment_response_purge_due
    ON minduel.assessment_response_purge_job (purge_at)
    WHERE completed_at IS NULL;

COMMENT ON TABLE minduel.assessment_response_purge_job IS
    'Durable idempotent schedule for deleting raw assessment answers after the approved retention window.';
