CREATE TABLE minduel.participant_profile (
    account_id uuid PRIMARY KEY,
    alias varchar(120) NOT NULL,
    alias_canonical varchar(120) NOT NULL,
    avatar_id uuid NOT NULL,
    bio varchar(1200) NULL,
    country_band varchar(40) NULL,
    education_band varchar(40) NULL,
    language char(2) NOT NULL,
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_participant_profile_account
        FOREIGN KEY (account_id) REFERENCES minduel.account (id) ON DELETE RESTRICT,
    CONSTRAINT fk_participant_profile_avatar
        FOREIGN KEY (avatar_id) REFERENCES minduel.avatar (id) ON DELETE RESTRICT,
    CONSTRAINT ck_participant_profile_alias_not_blank CHECK (length(btrim(alias)) > 0),
    CONSTRAINT ck_participant_profile_alias_canonical_not_blank CHECK (length(btrim(alias_canonical)) > 0),
    CONSTRAINT ck_participant_profile_language CHECK (language IN ('en', 'ar')),
    CONSTRAINT ck_participant_profile_version_nonnegative CHECK (version >= 0)
);

-- The single current profile row is the active alias assignment. Unicode
-- grapheme-count and content rules are enforced in the application layer.
CREATE UNIQUE INDEX uq_participant_profile_active_alias_canonical
    ON minduel.participant_profile (alias_canonical);

CREATE INDEX idx_participant_profile_avatar_id
    ON minduel.participant_profile (avatar_id);

CREATE TRIGGER participant_profile_set_updated_at
    BEFORE UPDATE ON minduel.participant_profile
    FOR EACH ROW EXECUTE FUNCTION minduel.set_updated_at();
