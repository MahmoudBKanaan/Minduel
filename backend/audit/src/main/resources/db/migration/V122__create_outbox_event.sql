-- Transactional outbox for reliable publication. payload_json is redacted: no
-- sensitive identity, tokens, speech, vectors, or score totals may be stored.
CREATE OR REPLACE FUNCTION minduel.outbox_event_payload_is_redacted(candidate jsonb)
RETURNS boolean
LANGUAGE sql
IMMUTABLE
STRICT
AS $$
    WITH RECURSIVE nodes(value) AS (
        SELECT candidate
        UNION ALL
        SELECT child.value
          FROM nodes parent
          CROSS JOIN LATERAL (
              SELECT object_value AS value
                FROM jsonb_each(parent.value) AS object_entry(object_key, object_value)
               WHERE jsonb_typeof(parent.value) = 'object'
              UNION ALL
              SELECT array_value
                FROM jsonb_array_elements(parent.value) AS array_entry(array_value)
               WHERE jsonb_typeof(parent.value) = 'array'
          ) child
    )
    SELECT jsonb_typeof(candidate) = 'object'
       AND NOT EXISTS (
            SELECT 1
              FROM nodes
              CROSS JOIN LATERAL jsonb_object_keys(nodes.value) AS discovered(key_name)
             WHERE jsonb_typeof(nodes.value) = 'object'
               AND lower(regexp_replace(discovered.key_name, '[^a-zA-Z0-9]', '', 'g')) IN (
                 'vector', 'striketotal', 'email', 'phonenumber', 'accesstoken', 'refreshtoken',
                 'privatidentity', 'privateidentity', 'reportnote', 'reportnotes', 'birthdate',
                 'dateofbirth', 'audio', 'recording', 'token', 'password', 'secret'
             )
       );
$$;

CREATE TABLE minduel.outbox_event (
    id uuid PRIMARY KEY,
    aggregate_type varchar(80) NOT NULL,
    aggregate_id uuid NOT NULL,
    event_type varchar(100) NOT NULL,
    payload_json jsonb NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    available_at timestamptz NOT NULL,
    published_at timestamptz NULL,
    attempts int NOT NULL DEFAULT 0,
    last_error_code varchar(80) NULL,
    CONSTRAINT ck_outbox_event_aggregate_type CHECK (length(btrim(aggregate_type)) BETWEEN 1 AND 80),
    CONSTRAINT ck_outbox_event_event_type CHECK (length(btrim(event_type)) BETWEEN 1 AND 100),
    CONSTRAINT ck_outbox_event_payload_object CHECK (jsonb_typeof(payload_json) = 'object'),
    CONSTRAINT ck_outbox_event_payload_redacted CHECK (
        minduel.outbox_event_payload_is_redacted(payload_json)
    ),
    CONSTRAINT ck_outbox_event_available CHECK (available_at >= created_at),
    CONSTRAINT ck_outbox_event_published CHECK (
        published_at IS NULL OR published_at >= created_at
    ),
    CONSTRAINT ck_outbox_event_attempts CHECK (attempts >= 0),
    CONSTRAINT ck_outbox_event_error_code CHECK (
        last_error_code IS NULL OR length(btrim(last_error_code)) BETWEEN 1 AND 80
    )
);

-- Primary worker poll: unpublished events ordered by availability.
CREATE INDEX idx_outbox_event_unpublished_available
    ON minduel.outbox_event (available_at)
    WHERE published_at IS NULL;

CREATE INDEX idx_outbox_event_aggregate
    ON minduel.outbox_event (aggregate_type, aggregate_id, created_at DESC);

COMMENT ON COLUMN minduel.outbox_event.payload_json IS
    'Redacted integration payload only; sensitive fields are rejected by constraint.';
