CREATE TABLE minduel.media_room_binding (
    battle_id uuid PRIMARY KEY REFERENCES minduel.battle(id) ON DELETE CASCADE,
    room_name varchar(64) NOT NULL UNIQUE,
    created_at timestamptz NOT NULL,
    closed_at timestamptz,
    CONSTRAINT ck_media_room_binding_name CHECK (room_name ~ '^mr_[0-9a-f]{32}$'),
    CONSTRAINT ck_media_room_binding_closed CHECK (closed_at IS NULL OR closed_at >= created_at)
);

ALTER TABLE minduel.battle_participant
    ADD CONSTRAINT uq_battle_participant_account_seat UNIQUE (battle_id, account_id, seat);

CREATE TABLE minduel.media_participant_binding (
    battle_id uuid NOT NULL REFERENCES minduel.battle(id) ON DELETE CASCADE,
    account_id uuid NOT NULL,
    seat varchar(1) NOT NULL,
    participant_identity varchar(64) NOT NULL UNIQUE,
    created_at timestamptz NOT NULL,
    revoked_at timestamptz,
    PRIMARY KEY (battle_id, account_id),
    UNIQUE (battle_id, seat),
    CONSTRAINT ck_media_participant_binding_seat CHECK (seat IN ('A', 'B')),
    CONSTRAINT ck_media_participant_binding_identity CHECK (participant_identity ~ '^mp_[0-9a-f]{32}$'),
    CONSTRAINT ck_media_participant_binding_revoked CHECK (revoked_at IS NULL OR revoked_at >= created_at),
    CONSTRAINT fk_media_participant_binding_owner
        FOREIGN KEY (battle_id, account_id, seat)
        REFERENCES minduel.battle_participant (battle_id, account_id, seat)
        ON DELETE CASCADE
);

CREATE INDEX ix_media_room_binding_open ON minduel.media_room_binding (battle_id) WHERE closed_at IS NULL;

COMMENT ON TABLE minduel.media_room_binding IS
    'Durable non-guessable LiveKit room binding for one battle; contains no participant-facing account identifier.';
COMMENT ON TABLE minduel.media_participant_binding IS
    'Durable non-guessable LiveKit participant binding to authoritative battle, account and seat.';
