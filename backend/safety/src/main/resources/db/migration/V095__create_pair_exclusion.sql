CREATE TABLE minduel.pair_exclusion (
    id uuid PRIMARY KEY,
    account_low uuid NOT NULL,
    account_high uuid NOT NULL,
    source_case_id uuid NOT NULL,
    active boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at timestamptz NULL,
    CONSTRAINT fk_pair_exclusion_account_low FOREIGN KEY (account_low) REFERENCES minduel.account(id),
    CONSTRAINT fk_pair_exclusion_account_high FOREIGN KEY (account_high) REFERENCES minduel.account(id),
    CONSTRAINT fk_pair_exclusion_source_case FOREIGN KEY (source_case_id) REFERENCES minduel.moderation_case(id),
    CONSTRAINT ck_pair_exclusion_canonical_order CHECK (account_low < account_high),
    CONSTRAINT ck_pair_exclusion_expiry CHECK (expires_at IS NULL OR expires_at >= created_at)
);

CREATE UNIQUE INDEX uq_pair_exclusion_active_pair
    ON minduel.pair_exclusion (account_low, account_high)
    WHERE active;

CREATE INDEX idx_pair_exclusion_active_expiry
    ON minduel.pair_exclusion (expires_at)
    WHERE active;

CREATE INDEX idx_pair_exclusion_source_case
    ON minduel.pair_exclusion (source_case_id);
