CREATE TABLE minduel.question (
    id uuid PRIMARY KEY,
    stable_key varchar(100) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    retired_at timestamptz NULL,
    CONSTRAINT uq_question_stable_key UNIQUE (stable_key),
    CONSTRAINT ck_question_stable_key_not_blank CHECK (length(btrim(stable_key)) > 0),
    CONSTRAINT ck_question_retired_after_created
        CHECK (retired_at IS NULL OR retired_at >= created_at)
);

CREATE INDEX idx_question_active_created
    ON minduel.question (created_at DESC)
    WHERE retired_at IS NULL;

COMMENT ON TABLE minduel.question IS
    'Stable conceptual question identity; participant content lives in governed versions.';
