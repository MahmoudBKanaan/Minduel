CREATE TABLE minduel.battle (
    id uuid PRIMARY KEY,
    match_reservation_id uuid NOT NULL,
    language char(2) NOT NULL,
    competition_version_id uuid NULL,
    state varchar(40) NOT NULL,
    current_round int NOT NULL DEFAULT 0,
    sequence bigint NOT NULL DEFAULT 0,
    version bigint NOT NULL DEFAULT 0,
    battle_rule_version varchar(40) NOT NULL,
    scoring_rule_version varchar(40) NOT NULL,
    progression_rule_version varchar(40) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    started_at timestamptz NULL,
    completed_at timestamptz NULL,
    termination_reason varchar(100) NULL,
    CONSTRAINT uq_battle_match_reservation UNIQUE (match_reservation_id),
    CONSTRAINT fk_battle_match_reservation
        FOREIGN KEY (match_reservation_id) REFERENCES minduel.match_reservation (id) ON DELETE RESTRICT,
    CONSTRAINT fk_battle_competition_version
        FOREIGN KEY (competition_version_id) REFERENCES minduel.competition_version (id) ON DELETE RESTRICT,
    CONSTRAINT ck_battle_language CHECK (language IN ('en', 'ar')),
    CONSTRAINT ck_battle_state
        CHECK (state IN ('LOBBY', 'ACTIVE', 'SCORING', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT ck_battle_current_round CHECK (current_round BETWEEN 0 AND 10),
    CONSTRAINT ck_battle_sequence_nonnegative CHECK (sequence >= 0),
    CONSTRAINT ck_battle_version_nonnegative CHECK (version >= 0),
    CONSTRAINT ck_battle_rule_version_not_blank
        CHECK (char_length(btrim(battle_rule_version)) BETWEEN 1 AND 40),
    CONSTRAINT ck_battle_scoring_rule_version_not_blank
        CHECK (char_length(btrim(scoring_rule_version)) BETWEEN 1 AND 40),
    CONSTRAINT ck_battle_progression_rule_version_not_blank
        CHECK (char_length(btrim(progression_rule_version)) BETWEEN 1 AND 40),
    CONSTRAINT ck_battle_started_after_created
        CHECK (started_at IS NULL OR started_at >= created_at),
    CONSTRAINT ck_battle_completed_after_started
        CHECK (completed_at IS NULL OR completed_at >= COALESCE(started_at, created_at)),
    CONSTRAINT ck_battle_final_timestamp
        CHECK (state NOT IN ('COMPLETED', 'CANCELLED') OR completed_at IS NOT NULL)
);

CREATE OR REPLACE FUNCTION minduel.protect_final_battle_rule_versions()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    IF (OLD.state IN ('COMPLETED', 'CANCELLED') OR NEW.state IN ('COMPLETED', 'CANCELLED'))
            AND (NEW.battle_rule_version IS DISTINCT FROM OLD.battle_rule_version
                OR NEW.scoring_rule_version IS DISTINCT FROM OLD.scoring_rule_version
                OR NEW.progression_rule_version IS DISTINCT FROM OLD.progression_rule_version) THEN
        RAISE EXCEPTION 'battle rule versions are immutable at finalisation'
            USING ERRCODE = '23514',
                CONSTRAINT = 'trg_battle_final_rule_versions_immutable';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_battle_final_rule_versions_immutable
BEFORE UPDATE ON minduel.battle
FOR EACH ROW EXECUTE FUNCTION minduel.protect_final_battle_rule_versions();

CREATE INDEX idx_battle_state_created
    ON minduel.battle (state, created_at DESC);

COMMENT ON TABLE minduel.battle IS
    'Authoritative battle aggregate retaining immutable governing rule versions at finalisation.';
