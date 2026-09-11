ALTER TABLE minduel.privacy_request
    ADD COLUMN job_attempts integer NOT NULL DEFAULT 0,
    ADD COLUMN next_attempt_at timestamptz,
    ADD COLUMN last_error_code varchar(100),
    ADD COLUMN dead_lettered_at timestamptz;

ALTER TABLE minduel.privacy_request
    ADD CONSTRAINT privacy_request_job_attempts_check
        CHECK (job_attempts BETWEEN 0 AND 5),
    ADD CONSTRAINT privacy_request_dead_letter_check
        CHECK ((status = 'FAILED') OR dead_lettered_at IS NULL);

CREATE INDEX idx_privacy_request_due_job
    ON minduel.privacy_request (type, status, COALESCE(next_attempt_at, due_at), due_at)
    WHERE status = 'REQUESTED';
