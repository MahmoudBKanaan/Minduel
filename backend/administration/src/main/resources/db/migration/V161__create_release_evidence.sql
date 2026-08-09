CREATE TABLE minduel.release_evidence (
    id uuid PRIMARY KEY,
    release_key varchar(80) NOT NULL,
    evidence_type varchar(60) NOT NULL,
    title varchar(200) NOT NULL,
    status varchar(20) NOT NULL,
    source_ref varchar(500) NOT NULL,
    summary varchar(2000) NOT NULL,
    evidence_version bigint NOT NULL,
    collected_by uuid NOT NULL REFERENCES minduel.account(id) ON DELETE RESTRICT,
    collected_at timestamptz NOT NULL,
    correlation_id uuid NOT NULL,
    CONSTRAINT uq_release_evidence_version UNIQUE (release_key, evidence_type, evidence_version),
    CONSTRAINT ck_release_evidence_release_key CHECK (length(btrim(release_key)) BETWEEN 1 AND 80),
    CONSTRAINT ck_release_evidence_type CHECK (length(btrim(evidence_type)) BETWEEN 1 AND 60),
    CONSTRAINT ck_release_evidence_title CHECK (length(btrim(title)) BETWEEN 1 AND 200),
    CONSTRAINT ck_release_evidence_status CHECK (status IN ('COLLECTED','PASSED','FAILED','WAIVED')),
    CONSTRAINT ck_release_evidence_source CHECK (length(btrim(source_ref)) BETWEEN 1 AND 500),
    CONSTRAINT ck_release_evidence_summary CHECK (length(btrim(summary)) BETWEEN 1 AND 2000),
    CONSTRAINT ck_release_evidence_version CHECK (evidence_version >= 1)
);

CREATE INDEX idx_release_evidence_release_time
    ON minduel.release_evidence(release_key, collected_at DESC);

CREATE INDEX idx_release_evidence_status_time
    ON minduel.release_evidence(status, collected_at DESC);

CREATE OR REPLACE FUNCTION minduel.reject_release_evidence_mutation()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'release_evidence is append-only' USING ERRCODE = '55000';
END;
$$;

CREATE TRIGGER trg_release_evidence_reject_update
    BEFORE UPDATE OR DELETE ON minduel.release_evidence
    FOR EACH ROW EXECUTE FUNCTION minduel.reject_release_evidence_mutation();

COMMENT ON TABLE minduel.release_evidence IS
    'Append-only, versioned local release evidence; source_ref contains a reference, never a secret or evidence payload.';
