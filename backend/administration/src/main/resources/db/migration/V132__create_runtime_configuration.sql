-- Environment-scoped runtime configuration with typed JSON values.
-- value_json MUST be an object envelope: {"type":"<name>","value":...} validated by schema_version.
CREATE TABLE minduel.runtime_configuration (
    id uuid PRIMARY KEY,
    key varchar(100) NOT NULL,
    value_json jsonb NOT NULL,
    schema_version int NOT NULL,
    version bigint NOT NULL DEFAULT 0,
    environment varchar(20) NOT NULL,
    updated_by uuid NOT NULL,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_runtime_configuration_updated_by
        FOREIGN KEY (updated_by) REFERENCES minduel.account (id) ON DELETE RESTRICT,
    CONSTRAINT uq_runtime_configuration_key_environment UNIQUE (key, environment),
    CONSTRAINT ck_runtime_configuration_key CHECK (length(btrim(key)) BETWEEN 1 AND 100),
    CONSTRAINT ck_runtime_configuration_schema_version CHECK (schema_version >= 1),
    CONSTRAINT ck_runtime_configuration_version CHECK (version >= 0),
    CONSTRAINT ck_runtime_configuration_environment CHECK (
        environment IN ('LOCAL', 'ACADEMIC', 'STAGING', 'PRODUCTION')
    ),
    CONSTRAINT ck_runtime_configuration_value_object CHECK (jsonb_typeof(value_json) = 'object'),
    CONSTRAINT ck_runtime_configuration_value_typed CHECK (
        (value_json ? 'type')
        AND jsonb_typeof(value_json -> 'type') = 'string'
        AND length(btrim(value_json ->> 'type')) BETWEEN 1 AND 80
        AND (value_json ? 'value')
    )
);

CREATE INDEX idx_runtime_configuration_environment_key
    ON minduel.runtime_configuration (environment, key);

CREATE INDEX idx_runtime_configuration_updated_at
    ON minduel.runtime_configuration (updated_at DESC);

CREATE TRIGGER runtime_configuration_set_updated_at
    BEFORE UPDATE ON minduel.runtime_configuration
    FOR EACH ROW
    EXECUTE FUNCTION minduel.set_updated_at();
