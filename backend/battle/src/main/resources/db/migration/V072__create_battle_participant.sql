CREATE TABLE minduel.battle_participant (
    id uuid PRIMARY KEY,
    battle_id uuid NOT NULL,
    account_id uuid NOT NULL,
    seat char(1) NOT NULL,
    public_alias_snapshot varchar(120) NOT NULL,
    avatar_snapshot uuid NOT NULL,
    connected boolean NOT NULL DEFAULT false,
    joined_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    left_at timestamptz NULL,
    CONSTRAINT fk_battle_participant_battle
        FOREIGN KEY (battle_id) REFERENCES minduel.battle (id) ON DELETE RESTRICT,
    CONSTRAINT fk_battle_participant_account
        FOREIGN KEY (account_id) REFERENCES minduel.account (id) ON DELETE RESTRICT,
    CONSTRAINT uq_battle_participant_seat UNIQUE (battle_id, seat),
    CONSTRAINT uq_battle_participant_account UNIQUE (battle_id, account_id),
    CONSTRAINT ck_battle_participant_seat CHECK (seat IN ('A', 'B')),
    CONSTRAINT ck_battle_participant_alias_not_blank
        CHECK (char_length(btrim(public_alias_snapshot)) BETWEEN 1 AND 120),
    CONSTRAINT ck_battle_participant_left_after_joined
        CHECK (left_at IS NULL OR left_at >= joined_at)
);

CREATE INDEX idx_battle_participant_account_battle
    ON minduel.battle_participant (account_id, battle_id);

COMMENT ON TABLE minduel.battle_participant IS
    'Battle participant seat with minimised public identity snapshots and connection state.';
