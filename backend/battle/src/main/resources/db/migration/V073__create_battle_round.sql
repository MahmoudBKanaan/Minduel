CREATE TABLE minduel.battle_round (
    id uuid PRIMARY KEY,
    battle_id uuid NOT NULL,
    round_number integer NOT NULL,
    question_version_id uuid NOT NULL,
    first_speaker_seat char(1) NOT NULL,
    state varchar(40) NOT NULL,
    started_at timestamptz NULL,
    completed_at timestamptz NULL,
    answer_deadline timestamptz NULL,
    score_deadline timestamptz NULL,
    fairness_deadline timestamptz NULL,
    discussion_deadline timestamptz NULL,
    readiness_deadline timestamptz NULL,
    CONSTRAINT fk_battle_round_battle
        FOREIGN KEY (battle_id) REFERENCES minduel.battle(id),
    CONSTRAINT fk_battle_round_question_version
        FOREIGN KEY (question_version_id) REFERENCES minduel.question_version(id),
    CONSTRAINT uq_battle_round_number UNIQUE (battle_id, round_number),
    CONSTRAINT ck_battle_round_number CHECK (round_number BETWEEN 1 AND 10),
    CONSTRAINT ck_battle_round_first_speaker CHECK (first_speaker_seat IN ('A', 'B')),
    CONSTRAINT ck_battle_round_state CHECK (
        state IN ('PENDING', 'ANSWERING', 'SCORING', 'FAIRNESS', 'DISCUSSION', 'READY', 'COMPLETED', 'TERMINATED')
    ),
    CONSTRAINT ck_battle_round_completion CHECK (completed_at IS NULL OR started_at IS NOT NULL),
    CONSTRAINT ck_battle_round_time_order CHECK (
        completed_at IS NULL OR completed_at >= started_at
    )
);

CREATE INDEX idx_battle_round_battle_state
    ON minduel.battle_round (battle_id, state, round_number);

CREATE INDEX idx_battle_round_question_version
    ON minduel.battle_round (question_version_id);
