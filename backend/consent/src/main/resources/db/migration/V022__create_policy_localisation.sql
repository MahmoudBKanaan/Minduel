CREATE TABLE minduel.policy_localisation (
    id uuid PRIMARY KEY,
    policy_document_id uuid NOT NULL,
    language char(2) NOT NULL,
    title varchar(200) NOT NULL,
    body text NOT NULL,
    body_hash char(64) NOT NULL,
    CONSTRAINT fk_policy_localisation_document
        FOREIGN KEY (policy_document_id) REFERENCES minduel.policy_document (id) ON DELETE RESTRICT,
    CONSTRAINT uq_policy_localisation_document_language UNIQUE (policy_document_id, language),
    CONSTRAINT ck_policy_localisation_language CHECK (language IN ('en', 'ar')),
    CONSTRAINT ck_policy_localisation_title_not_blank CHECK (length(btrim(title)) > 0),
    CONSTRAINT ck_policy_localisation_body_not_blank CHECK (length(btrim(body)) > 0),
    CONSTRAINT ck_policy_localisation_body_hash_sha256 CHECK (body_hash ~ '^[0-9a-f]{64}$')
);
