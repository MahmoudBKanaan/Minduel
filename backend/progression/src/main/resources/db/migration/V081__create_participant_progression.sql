CREATE TABLE minduel.participant_progression (
    account_id uuid PRIMARY KEY,
    total_experience numeric(7,2) NOT NULL DEFAULT 0,
    title_index smallint NOT NULL DEFAULT 0,
    version bigint NOT NULL DEFAULT 0,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_participant_progression_account
        FOREIGN KEY (account_id) REFERENCES minduel.account(id),
    CONSTRAINT ck_participant_progression_experience CHECK (
        total_experience BETWEEN 0 AND 1000
    ),
    CONSTRAINT ck_participant_progression_title CHECK (title_index BETWEEN 0 AND 9),
    CONSTRAINT ck_participant_progression_version CHECK (version >= 0)
);

CREATE INDEX idx_participant_progression_title_experience
    ON minduel.participant_progression (title_index, total_experience DESC);

CREATE TRIGGER participant_progression_set_updated_at
BEFORE UPDATE ON minduel.participant_progression
FOR EACH ROW EXECUTE FUNCTION minduel.set_updated_at();
