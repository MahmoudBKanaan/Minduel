-- Channel preferences for an account. Security notifications remain mandatory
-- where legally required and cannot be disabled in storage for Version 1.
CREATE TABLE minduel.notification_preference (
    account_id uuid PRIMARY KEY,
    match_enabled boolean NOT NULL DEFAULT true,
    security_enabled boolean NOT NULL DEFAULT true,
    moderation_enabled boolean NOT NULL DEFAULT true,
    operations_enabled boolean NOT NULL DEFAULT true,
    marketing_enabled boolean NOT NULL DEFAULT false,
    version bigint NOT NULL DEFAULT 0,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_notification_preference_account
        FOREIGN KEY (account_id) REFERENCES minduel.account (id) ON DELETE RESTRICT,
    CONSTRAINT ck_notification_preference_security_required CHECK (security_enabled = true),
    CONSTRAINT ck_notification_preference_version CHECK (version >= 0)
);

CREATE INDEX idx_notification_preference_updated
    ON minduel.notification_preference (updated_at DESC);

CREATE TRIGGER notification_preference_set_updated_at
    BEFORE UPDATE ON minduel.notification_preference
    FOR EACH ROW
    EXECUTE FUNCTION minduel.set_updated_at();
