-- Durable local notification dispatch state. Message bodies and destination tokens are deliberately
-- excluded: the ledger stores only a reviewed template key and operational delivery metadata.
ALTER TABLE minduel.notification_delivery
    ADD COLUMN next_attempt_at timestamptz NULL,
    ADD COLUMN claimed_until timestamptz NULL,
    ADD COLUMN last_error_code varchar(80) NULL;

UPDATE minduel.notification_delivery
   SET next_attempt_at = created_at
 WHERE status = 'PENDING' AND next_attempt_at IS NULL;

ALTER TABLE minduel.notification_delivery
    ALTER COLUMN next_attempt_at SET DEFAULT CURRENT_TIMESTAMP;

ALTER TABLE minduel.notification_delivery
    DROP CONSTRAINT ck_notification_delivery_status,
    ADD CONSTRAINT ck_notification_delivery_status CHECK (
        status IN ('PENDING', 'SENT', 'DELIVERED', 'FAILED', 'SKIPPED', 'INVALID_TOKEN')
    ),
    ADD CONSTRAINT ck_notification_delivery_error_code CHECK (
        last_error_code IS NULL OR length(btrim(last_error_code)) BETWEEN 1 AND 80
    );

CREATE INDEX idx_notification_delivery_due
    ON minduel.notification_delivery (next_attempt_at, claimed_until)
    WHERE status = 'PENDING';

COMMENT ON COLUMN minduel.notification_delivery.next_attempt_at IS
    'Retry schedule for the local notification dispatcher.';
COMMENT ON COLUMN minduel.notification_delivery.claimed_until IS
    'Short SKIP LOCKED claim recovery window; never a participant-visible timer.';
COMMENT ON COLUMN minduel.notification_delivery.last_error_code IS
    'Bounded operational code only; exception messages and sensitive payloads are never stored.';

-- Background workers use PostgreSQL transaction advisory locks. No row is required: the lock is
-- cluster-wide, bound to the transaction/connection and automatically released on process failure.
