CREATE TABLE minduel.answer_turn (
    id uuid PRIMARY KEY,
    battle_round_id uuid NOT NULL,
    speaker_participant_id uuid NOT NULL,
    ordinal smallint NOT NULL,
    state varchar(20) NOT NULL,
    started_at timestamptz NULL,
    completed_at timestamptz NULL,
    timed_out boolean NOT NULL DEFAULT false,
    CONSTRAINT fk_answer_turn_battle_round
        FOREIGN KEY (battle_round_id) REFERENCES minduel.battle_round(id),
    CONSTRAINT fk_answer_turn_speaker_participant
        FOREIGN KEY (speaker_participant_id) REFERENCES minduel.battle_participant(id),
    CONSTRAINT uq_answer_turn_round_ordinal UNIQUE (battle_round_id, ordinal),
    CONSTRAINT ck_answer_turn_ordinal CHECK (ordinal IN (1, 2)),
    CONSTRAINT ck_answer_turn_state CHECK (state IN ('PENDING', 'STARTED', 'COMPLETED', 'TIMED_OUT')),
    CONSTRAINT ck_answer_turn_started_state CHECK (state = 'PENDING' OR started_at IS NOT NULL),
    CONSTRAINT ck_answer_turn_completed_state CHECK (
        (state IN ('COMPLETED', 'TIMED_OUT')) = (completed_at IS NOT NULL)
    ),
    CONSTRAINT ck_answer_turn_time_order CHECK (
        completed_at IS NULL OR completed_at >= started_at
    ),
    CONSTRAINT ck_answer_turn_timeout_state CHECK (timed_out = (state = 'TIMED_OUT'))
);

CREATE INDEX idx_answer_turn_speaker_state
    ON minduel.answer_turn (speaker_participant_id, state);
