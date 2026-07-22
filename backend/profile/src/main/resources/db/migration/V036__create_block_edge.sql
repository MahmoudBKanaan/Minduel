CREATE TABLE minduel.block_edge (
    id uuid PRIMARY KEY,
    blocker_account_id uuid NOT NULL,
    blocked_account_id uuid NOT NULL,
    context_type varchar(20) NOT NULL,
    context_id uuid NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    removed_at timestamptz NULL,
    CONSTRAINT fk_block_edge_blocker
        FOREIGN KEY (blocker_account_id) REFERENCES minduel.account (id) ON DELETE RESTRICT,
    CONSTRAINT fk_block_edge_blocked
        FOREIGN KEY (blocked_account_id) REFERENCES minduel.account (id) ON DELETE RESTRICT,
    CONSTRAINT ck_block_edge_distinct_accounts CHECK (blocker_account_id <> blocked_account_id),
    CONSTRAINT ck_block_edge_context_type CHECK (context_type IN ('BATTLE', 'REPORT', 'HISTORY')),
    CONSTRAINT ck_block_edge_removal_after_creation CHECK (removed_at IS NULL OR removed_at >= created_at)
);

CREATE UNIQUE INDEX uq_block_edge_active_pair
    ON minduel.block_edge (blocker_account_id, blocked_account_id)
    WHERE removed_at IS NULL;

CREATE INDEX idx_block_edge_active_blocker
    ON minduel.block_edge (blocker_account_id, blocked_account_id)
    WHERE removed_at IS NULL;

CREATE INDEX idx_block_edge_active_blocked
    ON minduel.block_edge (blocked_account_id, blocker_account_id)
    WHERE removed_at IS NULL;

COMMENT ON TABLE minduel.block_edge IS
    'Directional block lifecycle; active lookups must check both participant directions.';
