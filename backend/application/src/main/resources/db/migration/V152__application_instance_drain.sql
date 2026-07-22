CREATE TABLE minduel.application_instance (
    instance_id varchar(200) PRIMARY KEY,
    state varchar(20) NOT NULL,
    started_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    draining_at timestamptz NULL,
    terminated_at timestamptz NULL,
    CONSTRAINT ck_application_instance_state CHECK (state IN ('RUNNING', 'DRAINING', 'TERMINATED')),
    CONSTRAINT ck_application_instance_drain_time CHECK (draining_at IS NULL OR draining_at >= started_at),
    CONSTRAINT ck_application_instance_termination CHECK (terminated_at IS NULL OR (draining_at IS NOT NULL AND terminated_at >= draining_at))
);

CREATE INDEX idx_application_instance_state ON minduel.application_instance(state, draining_at);

COMMENT ON TABLE minduel.application_instance IS
    'Application lifecycle registry used to stop assignment and prove durable live-battle drain before termination.';
