CREATE TABLE minduel.moderation_evidence_metadata (
    id uuid PRIMARY KEY,
    case_id uuid NOT NULL REFERENCES minduel.moderation_case(id) ON DELETE RESTRICT,
    evidence_type varchar(40) NOT NULL,
    source_object_type varchar(40) NOT NULL,
    source_object_id uuid,
    metadata jsonb NOT NULL DEFAULT '{}'::jsonb,
    purpose varchar(100) NOT NULL,
    collected_by uuid NOT NULL REFERENCES minduel.account(id) ON DELETE RESTRICT,
    created_at timestamptz NOT NULL,
    CONSTRAINT ck_moderation_evidence_type CHECK (length(btrim(evidence_type)) BETWEEN 1 AND 40),
    CONSTRAINT ck_moderation_evidence_source CHECK (length(btrim(source_object_type)) BETWEEN 1 AND 40),
    CONSTRAINT ck_moderation_evidence_metadata CHECK (jsonb_typeof(metadata) = 'object'),
    CONSTRAINT ck_moderation_evidence_purpose CHECK (length(btrim(purpose)) BETWEEN 1 AND 100)
);

CREATE INDEX ix_moderation_evidence_case_created
    ON minduel.moderation_evidence_metadata (case_id, created_at);

CREATE TABLE minduel.moderation_finding (
    id uuid PRIMARY KEY,
    case_id uuid NOT NULL REFERENCES minduel.moderation_case(id) ON DELETE RESTRICT,
    finding_code varchar(60) NOT NULL,
    determination varchar(20) NOT NULL,
    summary varchar(1000) NOT NULL,
    actor_id uuid NOT NULL REFERENCES minduel.account(id) ON DELETE RESTRICT,
    created_at timestamptz NOT NULL,
    CONSTRAINT ck_moderation_finding_code CHECK (length(btrim(finding_code)) BETWEEN 1 AND 60),
    CONSTRAINT ck_moderation_finding_determination CHECK (
        determination IN ('SUBSTANTIATED', 'UNSUBSTANTIATED', 'INCONCLUSIVE')
    ),
    CONSTRAINT ck_moderation_finding_summary CHECK (length(btrim(summary)) BETWEEN 1 AND 1000)
);

CREATE INDEX ix_moderation_finding_case_created
    ON minduel.moderation_finding (case_id, created_at);

CREATE TABLE minduel.moderation_case_link (
    case_id uuid NOT NULL REFERENCES minduel.moderation_case(id) ON DELETE RESTRICT,
    linked_case_id uuid NOT NULL REFERENCES minduel.moderation_case(id) ON DELETE RESTRICT,
    relation varchar(40) NOT NULL,
    reason varchar(500) NOT NULL,
    linked_by uuid NOT NULL REFERENCES minduel.account(id) ON DELETE RESTRICT,
    created_at timestamptz NOT NULL,
    PRIMARY KEY (case_id, linked_case_id, relation),
    CONSTRAINT ck_moderation_case_link_distinct CHECK (case_id <> linked_case_id),
    CONSTRAINT ck_moderation_case_link_relation CHECK (length(btrim(relation)) BETWEEN 1 AND 40),
    CONSTRAINT ck_moderation_case_link_reason CHECK (length(btrim(reason)) BETWEEN 1 AND 500)
);

CREATE INDEX ix_moderation_case_link_reverse
    ON minduel.moderation_case_link (linked_case_id, created_at);

ALTER TABLE minduel.appeal
    ADD COLUMN decision_reason varchar(1000);

ALTER TABLE minduel.appeal
    ADD CONSTRAINT ck_appeal_decision_reason CHECK (
        (decision IS NULL AND decision_reason IS NULL)
        OR (decision IS NOT NULL AND length(btrim(decision_reason)) BETWEEN 1 AND 1000)
    );

REVOKE ALL ON minduel.moderation_evidence_metadata,
    minduel.moderation_finding, minduel.moderation_case_link FROM PUBLIC;
