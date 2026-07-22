CREATE TABLE minduel.question_exposure (
    id uuid PRIMARY KEY,
    account_id uuid NOT NULL,
    question_version_id uuid NOT NULL,
    battle_id uuid NOT NULL,
    exposed_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_question_exposure_account
        FOREIGN KEY (account_id) REFERENCES minduel.account (id) ON DELETE RESTRICT,
    CONSTRAINT fk_question_exposure_question_version
        FOREIGN KEY (question_version_id) REFERENCES minduel.question_version (id) ON DELETE RESTRICT,
    CONSTRAINT uq_question_exposure_account_question_battle
        UNIQUE (account_id, question_version_id, battle_id)
);

CREATE INDEX idx_question_exposure_account_exposed
    ON minduel.question_exposure (account_id, exposed_at DESC);

COMMENT ON TABLE minduel.question_exposure IS
    'Append-only participant question exposure used to reduce recent prompt repetition.';
