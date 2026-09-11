ALTER TABLE minduel.outbox_event
    ADD COLUMN schema_version int NOT NULL DEFAULT 1,
    ADD COLUMN claimed_until timestamptz NULL,
    ADD COLUMN dead_lettered_at timestamptz NULL;

ALTER TABLE minduel.outbox_event
    ADD CONSTRAINT ck_outbox_event_schema_version CHECK (schema_version >= 1),
    ADD CONSTRAINT ck_outbox_event_dead_letter CHECK (
        dead_lettered_at IS NULL OR (published_at IS NULL AND dead_lettered_at >= created_at)
    );

DROP INDEX minduel.idx_outbox_event_unpublished_available;
CREATE INDEX idx_outbox_event_dispatchable
    ON minduel.outbox_event (available_at, claimed_until)
    WHERE published_at IS NULL AND dead_lettered_at IS NULL;

CREATE INDEX idx_outbox_event_dead_letter
    ON minduel.outbox_event (dead_lettered_at DESC)
    WHERE dead_lettered_at IS NOT NULL;

COMMENT ON COLUMN minduel.outbox_event.claimed_until IS
    'Short dispatcher lease acquired atomically with SKIP LOCKED semantics.';
COMMENT ON COLUMN minduel.outbox_event.dead_lettered_at IS
    'Visible terminal dispatch failure; surfaced through Prometheus and local logs.';
