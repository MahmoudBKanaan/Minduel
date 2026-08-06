CREATE OR REPLACE FUNCTION minduel.battle_event_payload_is_redacted(candidate jsonb)
RETURNS boolean
LANGUAGE sql
IMMUTABLE
STRICT
AS $$
    SELECT jsonb_typeof(candidate) = 'object'
       AND NOT EXISTS (
            SELECT 1
              FROM jsonb_path_query(candidate, 'lax $.** ? (@.type() == "object")') AS discovered(object_value)
              CROSS JOIN LATERAL jsonb_object_keys(discovered.object_value) AS object_key(key_name)
             WHERE lower(regexp_replace(object_key.key_name, '[^a-zA-Z0-9]', '', 'g')) IN (
                 'vector', 'striketotal', 'email', 'phonenumber', 'accesstoken', 'refreshtoken',
                 'privatidentity', 'privateidentity', 'reportnote', 'reportnotes', 'birthdate',
                 'dateofbirth', 'audio', 'recording'
             )
       );
$$;

CREATE TABLE minduel.battle_state_event (
    id uuid PRIMARY KEY,
    battle_id uuid NOT NULL,
    sequence bigint NOT NULL,
    event_type varchar(80) NOT NULL,
    payload_json jsonb NOT NULL,
    occurred_at timestamptz NOT NULL,
    correlation_id uuid NOT NULL,
    CONSTRAINT fk_battle_state_event_battle FOREIGN KEY (battle_id) REFERENCES minduel.battle(id),
    CONSTRAINT uq_battle_state_event_sequence UNIQUE (battle_id, sequence),
    CONSTRAINT ck_battle_state_event_sequence CHECK (sequence >= 0),
    CONSTRAINT ck_battle_state_event_type CHECK (length(btrim(event_type)) BETWEEN 1 AND 80),
    CONSTRAINT ck_battle_state_event_payload_object CHECK (jsonb_typeof(payload_json) = 'object'),
    CONSTRAINT ck_battle_state_event_payload_redacted CHECK (
        minduel.battle_event_payload_is_redacted(payload_json)
    )
);

CREATE INDEX idx_battle_state_event_battle_occurred
    ON minduel.battle_state_event (battle_id, occurred_at DESC);

CREATE INDEX idx_battle_state_event_correlation
    ON minduel.battle_state_event (correlation_id);

CREATE OR REPLACE FUNCTION minduel.reject_battle_state_event_mutation()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'battle_state_event is immutable' USING ERRCODE = '23514';
END;
$$;

CREATE TRIGGER trg_battle_state_event_immutable
BEFORE UPDATE OR DELETE ON minduel.battle_state_event
FOR EACH ROW EXECUTE FUNCTION minduel.reject_battle_state_event_mutation();
