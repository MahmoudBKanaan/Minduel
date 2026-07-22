CREATE TABLE minduel.profile_setting (
    id uuid PRIMARY KEY,
    account_id uuid NOT NULL,
    field_name varchar(60) NOT NULL,
    visible boolean NOT NULL,
    matching_enabled boolean NOT NULL,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_profile_setting_account
        FOREIGN KEY (account_id) REFERENCES minduel.account (id) ON DELETE RESTRICT,
    CONSTRAINT uq_profile_setting_account_field UNIQUE (account_id, field_name),
    CONSTRAINT ck_profile_setting_field_name_not_blank CHECK (length(btrim(field_name)) > 0)
);

COMMENT ON TABLE minduel.profile_setting IS
    'Visibility and matching permission are independent controls; neither implies the other.';

CREATE TRIGGER profile_setting_set_updated_at
    BEFORE UPDATE ON minduel.profile_setting
    FOR EACH ROW EXECUTE FUNCTION minduel.set_updated_at();
