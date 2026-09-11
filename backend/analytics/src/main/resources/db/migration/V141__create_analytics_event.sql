-- Minimised product analytics events. Payloads are bounded and redacted: no raw
-- affinity vectors, assessment answers, report notes, tokens, or speech.
CREATE OR REPLACE FUNCTION minduel.analytics_event_payload_is_redacted(candidate jsonb)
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
                 'vector', 'affinityvector', 'rawvector', 'vectorvalues',
                 'answer', 'answers', 'rawanswer', 'rawanswers', 'assessmentanswer',
                 'reportnote', 'reportnotes', 'note', 'notes',
                 'email', 'phonenumber', 'accesstoken', 'refreshtoken',
                 'privateidentity', 'privatidentity', 'birthdate', 'dateofbirth',
                 'audio', 'recording', 'token', 'password', 'secret', 'striketotal'
             )
       );
$$;

CREATE TABLE minduel.analytics_event (
    id uuid PRIMARY KEY,
    account_pseudonym uuid NULL,
    event_name varchar(100) NOT NULL,
    schema_version int NOT NULL,
    payload_json jsonb NOT NULL,
    consent_class varchar(20) NOT NULL,
    occurred_at timestamptz NOT NULL,
    CONSTRAINT ck_analytics_event_name CHECK (length(btrim(event_name)) BETWEEN 1 AND 100),
    CONSTRAINT ck_analytics_event_schema_version CHECK (schema_version >= 1),
    CONSTRAINT ck_analytics_event_payload_object CHECK (jsonb_typeof(payload_json) = 'object'),
    CONSTRAINT ck_analytics_event_payload_redacted CHECK (
        minduel.analytics_event_payload_is_redacted(payload_json)
    ),
    -- Bounded payload: serialized JSON at most 8 KiB.
    CONSTRAINT ck_analytics_event_payload_bounded CHECK (
        octet_length(convert_to(payload_json::text, 'UTF8')) <= 8192
    ),
    CONSTRAINT ck_analytics_event_consent_class CHECK (
        consent_class IN ('ESSENTIAL', 'OPTIONAL', 'EXPERIMENT')
    )
);

CREATE INDEX idx_analytics_event_occurred_at
    ON minduel.analytics_event (occurred_at DESC);

CREATE INDEX idx_analytics_event_name_occurred
    ON minduel.analytics_event (event_name, occurred_at DESC);

CREATE INDEX idx_analytics_event_pseudonym_occurred
    ON minduel.analytics_event (account_pseudonym, occurred_at DESC)
    WHERE account_pseudonym IS NOT NULL;

CREATE INDEX idx_analytics_event_consent_occurred
    ON minduel.analytics_event (consent_class, occurred_at DESC);

COMMENT ON TABLE minduel.analytics_event IS
    'Minimised analytics; payload redacted of vectors/answers/report notes and size-bounded.';

COMMENT ON COLUMN minduel.analytics_event.account_pseudonym IS
    'Rotated technical pseudonym; never the private account id.';

COMMENT ON COLUMN minduel.analytics_event.payload_json IS
    'Bounded redacted event properties only; no raw vectors, answers or report notes.';
