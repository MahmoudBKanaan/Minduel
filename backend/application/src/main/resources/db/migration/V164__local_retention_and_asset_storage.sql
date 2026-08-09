-- Bounded, derived pairing history used only for recent-rematch scoring.
CREATE TABLE minduel.recent_pairing (
    battle_id uuid PRIMARY KEY REFERENCES minduel.battle(id) ON DELETE CASCADE,
    account_low uuid NOT NULL REFERENCES minduel.account(id) ON DELETE CASCADE,
    account_high uuid NOT NULL REFERENCES minduel.account(id) ON DELETE CASCADE,
    paired_at timestamptz NOT NULL,
    CONSTRAINT ck_recent_pairing_order CHECK (account_low < account_high)
);

CREATE INDEX idx_recent_pairing_pair_time
    ON minduel.recent_pairing(account_low, account_high, paired_at DESC);
CREATE INDEX idx_recent_pairing_expiry ON minduel.recent_pairing(paired_at);

INSERT INTO minduel.recent_pairing(battle_id, account_low, account_high, paired_at)
SELECT b.id,
       (array_agg(bp.account_id ORDER BY bp.account_id))[1],
       (array_agg(bp.account_id ORDER BY bp.account_id))[2],
       b.created_at
  FROM minduel.battle b
  JOIN minduel.battle_participant bp ON bp.battle_id = b.id
 GROUP BY b.id, b.created_at
HAVING count(*) = 2
ON CONFLICT (battle_id) DO NOTHING;

CREATE OR REPLACE FUNCTION minduel.capture_recent_pairing()
RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    other_account uuid;
    battle_created timestamptz;
BEGIN
    SELECT account_id INTO other_account
      FROM minduel.battle_participant
     WHERE battle_id = NEW.battle_id AND account_id <> NEW.account_id
     LIMIT 1;
    IF other_account IS NOT NULL THEN
        SELECT created_at INTO battle_created FROM minduel.battle WHERE id = NEW.battle_id;
        INSERT INTO minduel.recent_pairing(battle_id, account_low, account_high, paired_at)
        VALUES (
            NEW.battle_id,
            LEAST(NEW.account_id, other_account),
            GREATEST(NEW.account_id, other_account),
            battle_created
        ) ON CONFLICT (battle_id) DO NOTHING;
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_battle_participant_recent_pairing
AFTER INSERT ON minduel.battle_participant
FOR EACH ROW EXECUTE FUNCTION minduel.capture_recent_pairing();

-- Local object metadata. Export ownership remains in privacy_request; this registry is for
-- curated static assets and never makes an unapproved path reachable.
CREATE TABLE minduel.approved_static_asset (
    id uuid PRIMARY KEY,
    object_key varchar(255) NOT NULL UNIQUE,
    media_type varchar(100) NOT NULL,
    byte_size bigint NOT NULL,
    sha256 char(64) NOT NULL,
    approved_at timestamptz NOT NULL,
    expires_at timestamptz NULL,
    CONSTRAINT ck_asset_key CHECK (object_key ~ '^[A-Za-z0-9][A-Za-z0-9._/-]{0,254}$' AND object_key !~ '(^|/)\.\.(/|$)'),
    CONSTRAINT ck_asset_media_type CHECK (media_type IN ('image/png','image/webp','font/woff2','application/json')),
    CONSTRAINT ck_asset_size CHECK (byte_size BETWEEN 1 AND 5242880),
    CONSTRAINT ck_asset_hash CHECK (sha256 ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_asset_expiry CHECK (expires_at IS NULL OR expires_at > approved_at)
);

CREATE INDEX idx_approved_static_asset_expiry
    ON minduel.approved_static_asset(expires_at) WHERE expires_at IS NOT NULL;

CREATE TABLE minduel.local_retention_run (
    id uuid PRIMARY KEY,
    started_at timestamptz NOT NULL,
    completed_at timestamptz NOT NULL,
    counts jsonb NOT NULL,
    CONSTRAINT ck_retention_run_time CHECK (completed_at >= started_at),
    CONSTRAINT ck_retention_counts CHECK (jsonb_typeof(counts) = 'object')
);

COMMENT ON TABLE minduel.recent_pairing IS
    'Short-lived derived pair history for rematch scoring; durable battle history is authoritative.';
COMMENT ON TABLE minduel.approved_static_asset IS
    'Allow-list metadata for locally stored curated assets; paths are resolved under one configured root.';
COMMENT ON TABLE minduel.local_retention_run IS
    'Local operational evidence for clock-driven purpose-specific retention jobs.';
