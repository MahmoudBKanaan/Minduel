CREATE TABLE minduel.competition (
    id uuid PRIMARY KEY,
    stable_key varchar(100) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    retired_at timestamptz NULL,
    CONSTRAINT uq_competition_stable_key UNIQUE (stable_key),
    CONSTRAINT ck_competition_stable_key_not_blank CHECK (length(btrim(stable_key)) > 0),
    CONSTRAINT ck_competition_retired_after_created
        CHECK (retired_at IS NULL OR retired_at >= created_at)
);

CREATE INDEX idx_competition_active_created
    ON minduel.competition (created_at DESC)
    WHERE retired_at IS NULL;

COMMENT ON TABLE minduel.competition IS
    'Stable conceptual identity for a competition; participant content lives in immutable versions.';
