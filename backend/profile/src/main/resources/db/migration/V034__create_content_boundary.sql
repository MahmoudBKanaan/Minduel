CREATE TABLE minduel.content_boundary (
    id uuid PRIMARY KEY,
    account_id uuid NOT NULL,
    boundary_code varchar(60) NOT NULL,
    excluded boolean NOT NULL,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_content_boundary_account
        FOREIGN KEY (account_id) REFERENCES minduel.account (id) ON DELETE RESTRICT,
    CONSTRAINT uq_content_boundary_account_code UNIQUE (account_id, boundary_code),
    CONSTRAINT ck_content_boundary_code_not_blank CHECK (length(btrim(boundary_code)) > 0)
);

CREATE TRIGGER content_boundary_set_updated_at
    BEFORE UPDATE ON minduel.content_boundary
    FOR EACH ROW EXECUTE FUNCTION minduel.set_updated_at();
