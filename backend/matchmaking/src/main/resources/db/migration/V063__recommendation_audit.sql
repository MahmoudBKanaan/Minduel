-- Durable audit of competition recommendation sets after random match acceptance (KB §12 / FR-017).
-- Stores option versions and score components for authorised review; never stores affinity vectors
-- or protected question-selection seeds.

CREATE TABLE minduel.recommendation_audit (
    id uuid PRIMARY KEY,
    match_id uuid NOT NULL,
    account_a_id uuid NOT NULL,
    account_b_id uuid NOT NULL,
    language char(2) NOT NULL,
    option_competition_version_ids uuid[] NOT NULL,
    score_components jsonb NOT NULL DEFAULT '{}'::jsonb,
    algorithm_version varchar(40) NOT NULL,
    selection_version varchar(40) NOT NULL,
    selected_competition_version_id uuid NULL,
    neutral_fallback_used boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    selected_at timestamptz NULL,
    CONSTRAINT fk_recommendation_audit_match
        FOREIGN KEY (match_id) REFERENCES minduel.match_reservation (id) ON DELETE RESTRICT,
    CONSTRAINT fk_recommendation_audit_account_a
        FOREIGN KEY (account_a_id) REFERENCES minduel.account (id) ON DELETE RESTRICT,
    CONSTRAINT fk_recommendation_audit_account_b
        FOREIGN KEY (account_b_id) REFERENCES minduel.account (id) ON DELETE RESTRICT,
    CONSTRAINT ck_recommendation_audit_distinct_accounts CHECK (account_a_id <> account_b_id),
    CONSTRAINT ck_recommendation_audit_ordered_pair CHECK (account_a_id < account_b_id),
    CONSTRAINT ck_recommendation_audit_language CHECK (language IN ('en', 'ar')),
    CONSTRAINT ck_recommendation_audit_options_cardinality
        CHECK (cardinality(option_competition_version_ids) BETWEEN 1 AND 4),
    CONSTRAINT ck_recommendation_audit_score_components_object
        CHECK (jsonb_typeof(score_components) = 'object'),
    CONSTRAINT ck_recommendation_audit_algorithm_version_not_blank
        CHECK (char_length(btrim(algorithm_version)) BETWEEN 1 AND 40),
    CONSTRAINT ck_recommendation_audit_selection_version_not_blank
        CHECK (char_length(btrim(selection_version)) BETWEEN 1 AND 40),
    CONSTRAINT ck_recommendation_audit_selected_after_created
        CHECK (selected_at IS NULL OR selected_at >= created_at)
);

CREATE INDEX idx_recommendation_audit_match
    ON minduel.recommendation_audit (match_id);

CREATE INDEX idx_recommendation_audit_pair_created
    ON minduel.recommendation_audit (account_a_id, account_b_id, created_at DESC);

CREATE INDEX idx_recommendation_audit_selected
    ON minduel.recommendation_audit (selected_competition_version_id)
    WHERE selected_competition_version_id IS NOT NULL;

COMMENT ON TABLE minduel.recommendation_audit IS
    'Audit trail for four-option competition recommendations: pair, option versions, '
    'score components, algorithm/selection versions, chosen option and timestamps. '
    'Does not store affinity vectors or question-selection seeds.';

COMMENT ON COLUMN minduel.recommendation_audit.option_competition_version_ids IS
    'Ordered competition version IDs offered to the pair (1..4).';

COMMENT ON COLUMN minduel.recommendation_audit.score_components IS
    'Per-option score component map (no raw vectors).';

COMMENT ON COLUMN minduel.recommendation_audit.selected_competition_version_id IS
    'Competition version agreed by vote or neutral fallback; null until selection.';
