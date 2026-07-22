CREATE TABLE minduel.affinity_dimension (
    id smallint PRIMARY KEY,
    stable_key varchar(80) NOT NULL,
    group_key varchar(40) NOT NULL,
    low_pole_key varchar(120) NOT NULL,
    high_pole_key varchar(120) NOT NULL,
    version int NOT NULL,
    CONSTRAINT ck_affinity_dimension_id_range CHECK (id BETWEEN 1 AND 32),
    CONSTRAINT uq_affinity_dimension_stable_key UNIQUE (stable_key),
    CONSTRAINT ck_affinity_dimension_stable_key_not_blank CHECK (length(btrim(stable_key)) > 0),
    CONSTRAINT ck_affinity_dimension_group_key_not_blank CHECK (length(btrim(group_key)) > 0),
    CONSTRAINT ck_affinity_dimension_low_pole_key_not_blank CHECK (length(btrim(low_pole_key)) > 0),
    CONSTRAINT ck_affinity_dimension_high_pole_key_not_blank CHECK (length(btrim(high_pole_key)) > 0),
    CONSTRAINT ck_affinity_dimension_version_positive CHECK (version > 0)
);

COMMENT ON TABLE minduel.affinity_dimension IS
    'Versioned catalogue of exactly 32 permitted Affinity Vector dimensions; not a diagnostic model.';
