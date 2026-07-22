-- Persisted ten-question battle sets selected before round one (KB §12.4).
-- Stores a one-way seed fingerprint (protected seed reference) for authorised offline audit
-- reproduction — never the raw seed, which remains in sealed server-only storage if retained.

CREATE TABLE minduel.question_set (
    id uuid PRIMARY KEY,
    battle_id uuid NOT NULL,
    competition_version_id uuid NOT NULL,
    protected_seed_reference varchar(64) NOT NULL,
    selection_version varchar(40) NOT NULL,
    formula_version varchar(40) NOT NULL,
    question_version_ids uuid[] NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_question_set_battle UNIQUE (battle_id),
    CONSTRAINT ck_question_set_seed_reference_sha256
        CHECK (protected_seed_reference ~ '^[a-f0-9]{64}$'),
    CONSTRAINT ck_question_set_selection_version_not_blank
        CHECK (char_length(btrim(selection_version)) BETWEEN 1 AND 40),
    CONSTRAINT ck_question_set_formula_version_not_blank
        CHECK (char_length(btrim(formula_version)) BETWEEN 1 AND 40),
    CONSTRAINT ck_question_set_exactly_ten
        CHECK (cardinality(question_version_ids) = 10)
    -- Uniqueness of the ten version IDs is enforced in application code (TenQuestionSetGenerator)
    -- because PostgreSQL CHECK cannot use correlated subqueries over the row array reliably.
);

CREATE INDEX idx_question_set_battle
    ON minduel.question_set (battle_id);

CREATE INDEX idx_question_set_competition
    ON minduel.question_set (competition_version_id);

CREATE INDEX idx_question_set_seed_reference
    ON minduel.question_set (protected_seed_reference);

COMMENT ON TABLE minduel.question_set IS
    'Exactly ten ordered question version IDs for a battle, selected with a protected server seed. '
    'protected_seed_reference is a SHA-256 fingerprint only — raw seed is never stored here or '
    'exposed to clients; authorised offline audit loads seed material from sealed storage.';

COMMENT ON COLUMN minduel.question_set.protected_seed_reference IS
    'SHA-256 hex fingerprint of the protected selection seed (64 lowercase hex chars).';

COMMENT ON COLUMN minduel.question_set.question_version_ids IS
    'Ordered array of exactly ten unique question_version IDs served in the battle.';

COMMENT ON COLUMN minduel.question_set.selection_version IS
    'Version of the selection algorithm / policy (e.g. ten-question-v1).';

COMMENT ON COLUMN minduel.question_set.formula_version IS
    'Question score formula version (e.g. question-score-v1).';
