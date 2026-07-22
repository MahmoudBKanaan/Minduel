-- Tracks processor-side privacy operations (export/deletion propagation) without
-- storing sensitive payload content. Each request/processor/operation is unique.
CREATE TABLE minduel.processor_operation (
    id uuid PRIMARY KEY,
    privacy_request_id uuid NOT NULL,
    processor_key varchar(80) NOT NULL,
    operation varchar(30) NOT NULL,
    status varchar(30) NOT NULL,
    requested_at timestamptz NOT NULL,
    completed_at timestamptz NULL,
    evidence_ref varchar(255) NULL,
    CONSTRAINT fk_processor_operation_privacy_request
        FOREIGN KEY (privacy_request_id) REFERENCES minduel.privacy_request (id) ON DELETE RESTRICT,
    CONSTRAINT uq_processor_operation_request_processor_operation
        UNIQUE (privacy_request_id, processor_key, operation),
    CONSTRAINT ck_processor_operation_processor_key
        CHECK (length(btrim(processor_key)) BETWEEN 1 AND 80),
    CONSTRAINT ck_processor_operation_operation CHECK (
        operation IN ('DELETE', 'EXPORT', 'ANONYMISE', 'CONFIRM')
    ),
    CONSTRAINT ck_processor_operation_status CHECK (
        status IN ('REQUESTED', 'PROCESSING', 'COMPLETED', 'FAILED')
    ),
    CONSTRAINT ck_processor_operation_completed CHECK (
        completed_at IS NULL OR completed_at >= requested_at
    ),
    CONSTRAINT ck_processor_operation_terminal CHECK (
        (status IN ('COMPLETED', 'FAILED')) = (completed_at IS NOT NULL)
    ),
    CONSTRAINT ck_processor_operation_evidence_ref CHECK (
        evidence_ref IS NULL OR length(btrim(evidence_ref)) BETWEEN 1 AND 255
    )
);

CREATE INDEX idx_processor_operation_request_status
    ON minduel.processor_operation (privacy_request_id, status);

CREATE INDEX idx_processor_operation_status_requested
    ON minduel.processor_operation (status, requested_at);
