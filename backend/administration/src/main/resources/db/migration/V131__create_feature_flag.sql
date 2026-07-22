-- Environment-scoped feature flags. Changes are versioned and audited.
CREATE TABLE minduel.feature_flag (
    id uuid PRIMARY KEY,
    key varchar(100) NOT NULL,
    value_json jsonb NOT NULL,
    version bigint NOT NULL DEFAULT 0,
    environment varchar(20) NOT NULL,
    enabled boolean NOT NULL DEFAULT false,
    updated_by uuid NOT NULL,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_feature_flag_updated_by
        FOREIGN KEY (updated_by) REFERENCES minduel.account (id) ON DELETE RESTRICT,
    CONSTRAINT uq_feature_flag_key_environment UNIQUE (key, environment),
    CONSTRAINT ck_feature_flag_key CHECK (length(btrim(key)) BETWEEN 1 AND 100),
    CONSTRAINT ck_feature_flag_value_object CHECK (jsonb_typeof(value_json) = 'object'),
    CONSTRAINT ck_feature_flag_version CHECK (version >= 0),
    CONSTRAINT ck_feature_flag_environment CHECK (
        environment IN ('LOCAL', 'ACADEMIC', 'STAGING', 'PRODUCTION')
    )
);

CREATE INDEX idx_feature_flag_environment_enabled
    ON minduel.feature_flag (environment, enabled, key);

CREATE INDEX idx_feature_flag_updated_at
    ON minduel.feature_flag (updated_at DESC);

CREATE TABLE minduel.feature_flag_audit (
    id uuid PRIMARY KEY,
    feature_flag_id uuid NOT NULL,
    key varchar(100) NOT NULL,
    environment varchar(20) NOT NULL,
    previous_value_json jsonb NULL,
    next_value_json jsonb NOT NULL,
    previous_enabled boolean NULL,
    next_enabled boolean NOT NULL,
    previous_version bigint NULL,
    next_version bigint NOT NULL,
    updated_by uuid NOT NULL,
    audited_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_feature_flag_audit_flag
        FOREIGN KEY (feature_flag_id) REFERENCES minduel.feature_flag (id) ON DELETE RESTRICT,
    CONSTRAINT fk_feature_flag_audit_updated_by
        FOREIGN KEY (updated_by) REFERENCES minduel.account (id) ON DELETE RESTRICT
);

CREATE INDEX idx_feature_flag_audit_flag_time
    ON minduel.feature_flag_audit (feature_flag_id, audited_at DESC);

CREATE OR REPLACE FUNCTION minduel.audit_feature_flag_change()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    IF TG_OP = 'INSERT' THEN
        INSERT INTO minduel.feature_flag_audit (
            id, feature_flag_id, key, environment,
            previous_value_json, next_value_json,
            previous_enabled, next_enabled,
            previous_version, next_version,
            updated_by
        ) VALUES (
            gen_random_uuid(), NEW.id, NEW.key, NEW.environment,
            NULL, NEW.value_json,
            NULL, NEW.enabled,
            NULL, NEW.version,
            NEW.updated_by
        );
        RETURN NEW;
    END IF;
    IF NEW.value_json IS DISTINCT FROM OLD.value_json
        OR NEW.enabled IS DISTINCT FROM OLD.enabled
        OR NEW.version IS DISTINCT FROM OLD.version THEN
        INSERT INTO minduel.feature_flag_audit (
            id, feature_flag_id, key, environment,
            previous_value_json, next_value_json,
            previous_enabled, next_enabled,
            previous_version, next_version,
            updated_by
        ) VALUES (
            gen_random_uuid(), NEW.id, NEW.key, NEW.environment,
            OLD.value_json, NEW.value_json,
            OLD.enabled, NEW.enabled,
            OLD.version, NEW.version,
            NEW.updated_by
        );
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_feature_flag_audit
AFTER INSERT OR UPDATE ON minduel.feature_flag
FOR EACH ROW EXECUTE FUNCTION minduel.audit_feature_flag_change();

CREATE TRIGGER feature_flag_set_updated_at
    BEFORE UPDATE ON minduel.feature_flag
    FOR EACH ROW
    EXECUTE FUNCTION minduel.set_updated_at();
