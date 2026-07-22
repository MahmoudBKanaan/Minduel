CREATE TABLE IF NOT EXISTS local_seed_manifest (
    fixture_id text PRIMARY KEY,
    description text NOT NULL
);

INSERT INTO local_seed_manifest (fixture_id, description)
VALUES ('minduel-local-v1', 'Deterministic synthetic local-development fixtures only')
ON CONFLICT (fixture_id) DO UPDATE SET description = EXCLUDED.description;
