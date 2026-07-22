CREATE TABLE minduel.peer_score (
    id uuid PRIMARY KEY,
    battle_id uuid NOT NULL,
    battle_round_id uuid NOT NULL,
    answer_turn_id uuid NOT NULL,
    scorer_participant_id uuid NOT NULL,
    recipient_participant_id uuid NOT NULL,
    score smallint NOT NULL,
    client_command_id uuid NOT NULL,
    submitted_at timestamptz NOT NULL,
    locked_at timestamptz NOT NULL,
    revealed_at timestamptz NULL,
    CONSTRAINT fk_peer_score_battle FOREIGN KEY (battle_id) REFERENCES minduel.battle(id),
    CONSTRAINT fk_peer_score_battle_round FOREIGN KEY (battle_round_id) REFERENCES minduel.battle_round(id),
    CONSTRAINT fk_peer_score_answer_turn FOREIGN KEY (answer_turn_id) REFERENCES minduel.answer_turn(id),
    CONSTRAINT fk_peer_score_scorer FOREIGN KEY (scorer_participant_id) REFERENCES minduel.battle_participant(id),
    CONSTRAINT fk_peer_score_recipient FOREIGN KEY (recipient_participant_id) REFERENCES minduel.battle_participant(id),
    CONSTRAINT ck_peer_score_range CHECK (score BETWEEN 0 AND 10),
    CONSTRAINT ck_peer_score_distinct_participants CHECK (scorer_participant_id <> recipient_participant_id),
    CONSTRAINT ck_peer_score_lock_order CHECK (locked_at >= submitted_at),
    CONSTRAINT ck_peer_score_reveal_order CHECK (revealed_at IS NULL OR revealed_at >= locked_at),
    CONSTRAINT uq_peer_score_battle_round_scorer UNIQUE (battle_id, battle_round_id, scorer_participant_id),
    CONSTRAINT uq_peer_score_client_command UNIQUE (client_command_id)
);

CREATE INDEX idx_peer_score_recipient_round
    ON minduel.peer_score (recipient_participant_id, battle_round_id);

CREATE INDEX idx_peer_score_battle_reveal
    ON minduel.peer_score (battle_id, revealed_at);
