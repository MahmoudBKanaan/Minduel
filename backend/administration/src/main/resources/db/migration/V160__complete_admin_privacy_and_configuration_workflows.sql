ALTER TABLE minduel.privacy_request
    ADD COLUMN identity_verification_status varchar(20) NOT NULL DEFAULT 'NOT_STARTED',
    ADD COLUMN identity_verification_method varchar(40) NULL,
    ADD COLUMN identity_verified_at timestamptz NULL,
    ADD COLUMN identity_verified_by uuid NULL REFERENCES minduel.account(id) ON DELETE RESTRICT,
    ADD CONSTRAINT ck_privacy_identity_status CHECK (
        identity_verification_status IN ('NOT_STARTED','PENDING','VERIFIED','FAILED','EXPIRED')
    ),
    ADD CONSTRAINT ck_privacy_identity_verified CHECK (
        (identity_verification_status = 'VERIFIED') =
        (identity_verified_at IS NOT NULL AND identity_verified_by IS NOT NULL)
    );

ALTER TABLE minduel.processor_operation
    ADD COLUMN version bigint NOT NULL DEFAULT 0,
    ADD CONSTRAINT ck_processor_operation_version CHECK (version >= 0);

CREATE TABLE minduel.privacy_request_exception (
    id uuid PRIMARY KEY,
    privacy_request_id uuid NOT NULL REFERENCES minduel.privacy_request(id) ON DELETE RESTRICT,
    exception_type varchar(40) NOT NULL,
    status varchar(20) NOT NULL DEFAULT 'OPEN',
    reason varchar(1000) NOT NULL,
    created_by uuid NOT NULL REFERENCES minduel.account(id) ON DELETE RESTRICT,
    created_at timestamptz NOT NULL,
    resolved_by uuid NULL REFERENCES minduel.account(id) ON DELETE RESTRICT,
    resolved_at timestamptz NULL,
    resolution_reason varchar(1000) NULL,
    version bigint NOT NULL DEFAULT 0,
    CONSTRAINT ck_privacy_exception_type CHECK (
        exception_type IN ('LEGAL_HOLD','IDENTITY_VERIFICATION','PROCESSOR_FAILURE','STATUTORY_EXCEPTION','MANUAL_REVIEW')
    ),
    CONSTRAINT ck_privacy_exception_status CHECK (status IN ('OPEN','RESOLVED')),
    CONSTRAINT ck_privacy_exception_reason CHECK (length(btrim(reason)) BETWEEN 1 AND 1000),
    CONSTRAINT ck_privacy_exception_resolution CHECK (
        (status = 'RESOLVED') =
        (resolved_by IS NOT NULL AND resolved_at IS NOT NULL AND resolution_reason IS NOT NULL)
    ),
    CONSTRAINT ck_privacy_exception_version CHECK (version >= 0)
);

CREATE INDEX idx_privacy_exception_request_status
    ON minduel.privacy_request_exception(privacy_request_id, status, created_at);

CREATE TABLE minduel.runtime_configuration_audit (
    id uuid PRIMARY KEY,
    runtime_configuration_id uuid NOT NULL REFERENCES minduel.runtime_configuration(id) ON DELETE RESTRICT,
    key varchar(100) NOT NULL,
    environment varchar(20) NOT NULL,
    previous_value_json jsonb NULL,
    next_value_json jsonb NOT NULL,
    previous_schema_version int NULL,
    next_schema_version int NOT NULL,
    previous_version bigint NULL,
    next_version bigint NOT NULL,
    updated_by uuid NOT NULL REFERENCES minduel.account(id) ON DELETE RESTRICT,
    audited_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_runtime_configuration_audit_config_time
    ON minduel.runtime_configuration_audit(runtime_configuration_id, audited_at DESC);

CREATE OR REPLACE FUNCTION minduel.audit_runtime_configuration_change()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO minduel.runtime_configuration_audit (
        id, runtime_configuration_id, key, environment,
        previous_value_json, next_value_json,
        previous_schema_version, next_schema_version,
        previous_version, next_version, updated_by
    ) VALUES (
        gen_random_uuid(), NEW.id, NEW.key, NEW.environment,
        CASE WHEN TG_OP = 'INSERT' THEN NULL ELSE OLD.value_json END, NEW.value_json,
        CASE WHEN TG_OP = 'INSERT' THEN NULL ELSE OLD.schema_version END, NEW.schema_version,
        CASE WHEN TG_OP = 'INSERT' THEN NULL ELSE OLD.version END, NEW.version, NEW.updated_by
    );
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_runtime_configuration_audit
AFTER INSERT OR UPDATE ON minduel.runtime_configuration
FOR EACH ROW EXECUTE FUNCTION minduel.audit_runtime_configuration_change();
