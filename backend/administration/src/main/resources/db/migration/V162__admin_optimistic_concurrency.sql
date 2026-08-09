-- Independent administrator consoles must never silently overwrite one another.
ALTER TABLE minduel.competition_version
    ADD COLUMN lock_version bigint NOT NULL DEFAULT 0,
    ADD CONSTRAINT ck_competition_version_lock_version CHECK (lock_version >= 0);

ALTER TABLE minduel.question_version
    ADD COLUMN lock_version bigint NOT NULL DEFAULT 0,
    ADD CONSTRAINT ck_question_version_lock_version CHECK (lock_version >= 0);

ALTER TABLE minduel.appeal
    ADD COLUMN version bigint NOT NULL DEFAULT 0,
    ADD CONSTRAINT ck_appeal_version CHECK (version >= 0);

ALTER TABLE minduel.legal_hold
    ADD COLUMN version bigint NOT NULL DEFAULT 0,
    ADD CONSTRAINT ck_legal_hold_version CHECK (version >= 0);

COMMENT ON COLUMN minduel.competition_version.lock_version IS
    'Optimistic concurrency token for administration mutations; distinct from the published content version.';
COMMENT ON COLUMN minduel.question_version.lock_version IS
    'Optimistic concurrency token for administration mutations; distinct from the published content version.';
