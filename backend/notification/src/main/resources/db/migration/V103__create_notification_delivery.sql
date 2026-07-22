-- Delivery attempt ledger for transactional notifications. Stores no message body,
-- tokens, vectors, speech, scores or other sensitive payload content.
CREATE TABLE minduel.notification_delivery (
    id uuid PRIMARY KEY,
    account_id uuid NOT NULL,
    event_id uuid NOT NULL,
    template_key varchar(100) NOT NULL,
    language char(2) NOT NULL,
    status varchar(20) NOT NULL,
    provider_message_id varchar(255) NULL,
    attempts int NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    delivered_at timestamptz NULL,
    CONSTRAINT fk_notification_delivery_account
        FOREIGN KEY (account_id) REFERENCES minduel.account (id) ON DELETE RESTRICT,
    CONSTRAINT uq_notification_delivery_event_account UNIQUE (event_id, account_id),
    CONSTRAINT ck_notification_delivery_template_key CHECK (length(btrim(template_key)) BETWEEN 1 AND 100),
    CONSTRAINT ck_notification_delivery_language CHECK (language IN ('en', 'ar')),
    CONSTRAINT ck_notification_delivery_status CHECK (
        status IN ('PENDING', 'SENT', 'DELIVERED', 'FAILED')
    ),
    CONSTRAINT ck_notification_delivery_provider_message_id CHECK (
        provider_message_id IS NULL OR length(btrim(provider_message_id)) BETWEEN 1 AND 255
    ),
    CONSTRAINT ck_notification_delivery_attempts CHECK (attempts >= 0),
    CONSTRAINT ck_notification_delivery_delivered CHECK (
        delivered_at IS NULL OR delivered_at >= created_at
    ),
    CONSTRAINT ck_notification_delivery_delivered_status CHECK (
        (status = 'DELIVERED') = (delivered_at IS NOT NULL)
    )
);

CREATE INDEX idx_notification_delivery_account_created
    ON minduel.notification_delivery (account_id, created_at DESC);

CREATE INDEX idx_notification_delivery_status_created
    ON minduel.notification_delivery (status, created_at);
