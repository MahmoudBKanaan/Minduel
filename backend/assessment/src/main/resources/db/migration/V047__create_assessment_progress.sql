CREATE TABLE minduel.assessment_progress (
    id uuid PRIMARY KEY,
    account_id uuid NOT NULL,
    assessment_version_id uuid NOT NULL,
    status varchar(20) NOT NULL,
    last_ordinal int NOT NULL,
    client_revision bigint NOT NULL,
    server_revision bigint NOT NULL,
    started_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    completed_at timestamptz NULL,
    CONSTRAINT fk_assessment_progress_account
        FOREIGN KEY (account_id) REFERENCES minduel.account (id) ON DELETE RESTRICT,
    CONSTRAINT fk_assessment_progress_version
        FOREIGN KEY (assessment_version_id) REFERENCES minduel.assessment_version (id) ON DELETE RESTRICT,
    CONSTRAINT ck_assessment_progress_status
        CHECK (status IN ('IN_PROGRESS', 'COMPLETED', 'INVALIDATED')),
    CONSTRAINT ck_assessment_progress_last_ordinal CHECK (last_ordinal BETWEEN 0 AND 100),
    CONSTRAINT ck_assessment_progress_client_revision_nonnegative CHECK (client_revision >= 0),
    CONSTRAINT ck_assessment_progress_server_revision_nonnegative CHECK (server_revision >= 0),
    CONSTRAINT ck_assessment_progress_updated_after_started CHECK (updated_at >= started_at),
    CONSTRAINT ck_assessment_progress_completed_state
        CHECK ((status = 'COMPLETED' AND completed_at IS NOT NULL)
            OR (status <> 'COMPLETED' AND completed_at IS NULL)),
    CONSTRAINT ck_assessment_progress_completed_after_started
        CHECK (completed_at IS NULL OR completed_at >= started_at)
);

CREATE UNIQUE INDEX uq_assessment_progress_active_account_version
    ON minduel.assessment_progress (account_id, assessment_version_id)
    WHERE status = 'IN_PROGRESS';

CREATE INDEX idx_assessment_progress_account_updated
    ON minduel.assessment_progress (account_id, updated_at DESC);

COMMENT ON TABLE minduel.assessment_progress IS
    'Owner-scoped assessment workflow state with server-revision optimistic concurrency.';
