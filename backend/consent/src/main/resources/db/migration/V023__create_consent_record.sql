CREATE TABLE minduel.consent_record (
    id uuid PRIMARY KEY,
    account_id uuid NOT NULL,
    consent_type varchar(40) NOT NULL,
    policy_document_id uuid NULL,
    decision varchar(20) NOT NULL,
    language char(2) NOT NULL,
    recorded_at timestamptz NOT NULL,
    source varchar(30) NOT NULL,
    evidence_json jsonb NOT NULL,
    CONSTRAINT fk_consent_record_account
        FOREIGN KEY (account_id) REFERENCES minduel.account (id) ON DELETE RESTRICT,
    CONSTRAINT fk_consent_record_policy_document
        FOREIGN KEY (policy_document_id) REFERENCES minduel.policy_document (id) ON DELETE RESTRICT,
    CONSTRAINT ck_consent_record_type_not_blank CHECK (length(btrim(consent_type)) > 0),
    CONSTRAINT ck_consent_record_decision CHECK (decision IN ('ACCEPT', 'WITHDRAW')),
    CONSTRAINT ck_consent_record_language CHECK (language IN ('en', 'ar')),
    CONSTRAINT ck_consent_record_source_not_blank CHECK (length(btrim(source)) > 0),
    CONSTRAINT ck_consent_record_evidence_object CHECK (jsonb_typeof(evidence_json) = 'object')
);

CREATE INDEX idx_consent_record_account_type_recorded
    ON minduel.consent_record (account_id, consent_type, recorded_at DESC);

CREATE OR REPLACE FUNCTION minduel.reject_immutable_mutation()
RETURNS trigger
LANGUAGE plpgsql
AS $function$
BEGIN
    RAISE EXCEPTION 'immutable table % cannot be %', TG_TABLE_NAME, TG_OP
        USING ERRCODE = '55000';
END;
$function$;

CREATE TRIGGER consent_record_reject_update
    BEFORE UPDATE ON minduel.consent_record
    FOR EACH ROW EXECUTE FUNCTION minduel.reject_immutable_mutation();

CREATE TRIGGER consent_record_reject_delete
    BEFORE DELETE ON minduel.consent_record
    FOR EACH ROW EXECUTE FUNCTION minduel.reject_immutable_mutation();
