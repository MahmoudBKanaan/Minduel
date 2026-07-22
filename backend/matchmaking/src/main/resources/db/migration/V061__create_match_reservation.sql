CREATE TABLE minduel.match_reservation (
    id uuid PRIMARY KEY,
    account_a_id uuid NOT NULL,
    account_b_id uuid NOT NULL,
    mode varchar(20) NOT NULL,
    language char(2) NOT NULL,
    competition_version_id uuid NULL,
    algorithm_version varchar(40) NOT NULL,
    score_components jsonb NOT NULL DEFAULT '{}'::jsonb,
    lease_version bigint NOT NULL,
    reserved_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at timestamptz NOT NULL,
    state varchar(20) NOT NULL,
    account_a_decision varchar(20) NULL,
    account_b_decision varchar(20) NULL,
    CONSTRAINT fk_match_reservation_account_a
        FOREIGN KEY (account_a_id) REFERENCES minduel.account (id) ON DELETE RESTRICT,
    CONSTRAINT fk_match_reservation_account_b
        FOREIGN KEY (account_b_id) REFERENCES minduel.account (id) ON DELETE RESTRICT,
    CONSTRAINT ck_match_reservation_distinct_accounts CHECK (account_a_id <> account_b_id),
    CONSTRAINT ck_match_reservation_ordered_pair CHECK (account_a_id < account_b_id),
    CONSTRAINT ck_match_reservation_mode CHECK (mode IN ('RANDOM', 'COMPETITION')),
    CONSTRAINT ck_match_reservation_language CHECK (language IN ('en', 'ar')),
    CONSTRAINT ck_match_reservation_algorithm_version_not_blank
        CHECK (char_length(btrim(algorithm_version)) BETWEEN 1 AND 40),
    CONSTRAINT ck_match_reservation_score_components_object
        CHECK (jsonb_typeof(score_components) = 'object'),
    CONSTRAINT ck_match_reservation_lease_version_nonnegative CHECK (lease_version >= 0),
    CONSTRAINT ck_match_reservation_expiry_after_reservation CHECK (expires_at > reserved_at),
    CONSTRAINT ck_match_reservation_state
        CHECK (state IN ('RESERVED', 'ACCEPTED', 'RELEASED', 'EXPIRED')),
    CONSTRAINT ck_match_reservation_account_a_decision
        CHECK (account_a_decision IS NULL OR account_a_decision IN ('ACCEPT', 'DECLINE')),
    CONSTRAINT ck_match_reservation_account_b_decision
        CHECK (account_b_decision IS NULL OR account_b_decision IN ('ACCEPT', 'DECLINE'))
);

CREATE UNIQUE INDEX uq_match_reservation_active_ordered_pair
    ON minduel.match_reservation (account_a_id, account_b_id)
    WHERE state IN ('RESERVED', 'ACCEPTED');

CREATE INDEX idx_match_reservation_active_expiry
    ON minduel.match_reservation (state, expires_at)
    WHERE state IN ('RESERVED', 'ACCEPTED');

CREATE INDEX idx_match_reservation_active_account_a
    ON minduel.match_reservation (account_a_id, expires_at DESC)
    WHERE state IN ('RESERVED', 'ACCEPTED');

CREATE INDEX idx_match_reservation_active_account_b
    ON minduel.match_reservation (account_b_id, expires_at DESC)
    WHERE state IN ('RESERVED', 'ACCEPTED');

COMMENT ON TABLE minduel.match_reservation IS
    'Canonical participant-pair lease with governed matching inputs and decisions.';
