-- KB §13.1 full content lifecycle: add IN_REVIEW and SUSPENDED to competition/question versions.

ALTER TABLE minduel.competition_version
    DROP CONSTRAINT IF EXISTS ck_competition_version_lifecycle;

ALTER TABLE minduel.competition_version
    ADD CONSTRAINT ck_competition_version_lifecycle
        CHECK (lifecycle IN ('DRAFT', 'IN_REVIEW', 'APPROVED', 'ACTIVE', 'SUSPENDED', 'RETIRED'));

ALTER TABLE minduel.question_version
    DROP CONSTRAINT IF EXISTS ck_question_version_lifecycle;

ALTER TABLE minduel.question_version
    ADD CONSTRAINT ck_question_version_lifecycle
        CHECK (lifecycle IN ('DRAFT', 'IN_REVIEW', 'APPROVED', 'ACTIVE', 'SUSPENDED', 'RETIRED'));
