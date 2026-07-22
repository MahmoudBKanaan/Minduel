CREATE TABLE minduel.avatar (
    id uuid PRIMARY KEY,
    version integer NOT NULL,
    asset_key varchar(255) NOT NULL,
    alt_en varchar(200) NOT NULL,
    alt_ar varchar(200) NOT NULL,
    lifecycle varchar(20) NOT NULL,
    licence_ref varchar(255) NOT NULL,
    content_hash char(64) NOT NULL,
    CONSTRAINT uq_avatar_id_version UNIQUE (id, version),
    CONSTRAINT ck_avatar_version_positive CHECK (version > 0),
    CONSTRAINT ck_avatar_asset_key_not_blank CHECK (length(btrim(asset_key)) > 0),
    CONSTRAINT ck_avatar_alt_en_not_blank CHECK (length(btrim(alt_en)) > 0),
    CONSTRAINT ck_avatar_alt_ar_not_blank CHECK (length(btrim(alt_ar)) > 0),
    CONSTRAINT ck_avatar_lifecycle CHECK (lifecycle IN ('DRAFT', 'ACTIVE', 'RETIRED')),
    CONSTRAINT ck_avatar_licence_ref_not_blank CHECK (length(btrim(licence_ref)) > 0),
    CONSTRAINT ck_avatar_content_hash_sha256 CHECK (content_hash ~ '^[0-9a-f]{64}$')
);

CREATE INDEX idx_avatar_lifecycle
    ON minduel.avatar (lifecycle);

CREATE OR REPLACE FUNCTION minduel.reject_active_avatar_asset_mutation()
RETURNS trigger
LANGUAGE plpgsql
AS $function$
BEGIN
    IF OLD.lifecycle IN ('ACTIVE', 'RETIRED')
       AND (NEW.asset_key IS DISTINCT FROM OLD.asset_key
            OR NEW.content_hash IS DISTINCT FROM OLD.content_hash) THEN
        RAISE EXCEPTION 'active avatar asset identity is immutable'
            USING ERRCODE = '55000';
    END IF;
    RETURN NEW;
END;
$function$;

CREATE TRIGGER avatar_protect_active_asset
    BEFORE UPDATE OF asset_key, content_hash ON minduel.avatar
    FOR EACH ROW EXECUTE FUNCTION minduel.reject_active_avatar_asset_mutation();
