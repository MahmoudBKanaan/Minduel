CREATE TABLE minduel.fairness_response (
    id uuid PRIMARY KEY,
    peer_score_id uuid NOT NULL,
    recipient_participant_id uuid NOT NULL,
    response varchar(20) NOT NULL,
    client_command_id uuid NULL,
    submitted_at timestamptz NOT NULL,
    strike_generated boolean NOT NULL DEFAULT false,
    CONSTRAINT fk_fairness_response_peer_score
        FOREIGN KEY (peer_score_id) REFERENCES minduel.peer_score(id),
    CONSTRAINT fk_fairness_response_recipient
        FOREIGN KEY (recipient_participant_id) REFERENCES minduel.battle_participant(id),
    CONSTRAINT uq_fairness_response_peer_score UNIQUE (peer_score_id),
    CONSTRAINT ck_fairness_response_value CHECK (response IN ('FAIR', 'UNFAIR', 'NO_RESPONSE')),
    CONSTRAINT ck_fairness_response_strike CHECK (NOT strike_generated OR response = 'UNFAIR')
);

CREATE UNIQUE INDEX uq_fairness_response_client_command
    ON minduel.fairness_response (client_command_id)
    WHERE client_command_id IS NOT NULL;

CREATE INDEX idx_fairness_response_recipient_submitted
    ON minduel.fairness_response (recipient_participant_id, submitted_at DESC);
