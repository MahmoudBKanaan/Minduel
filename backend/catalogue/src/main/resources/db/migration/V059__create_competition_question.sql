CREATE TABLE minduel.competition_question (
    competition_version_id uuid NOT NULL,
    question_version_id uuid NOT NULL,
    weight numeric(6,5) NOT NULL,
    PRIMARY KEY (competition_version_id, question_version_id),
    CONSTRAINT fk_competition_question_competition_version
        FOREIGN KEY (competition_version_id) REFERENCES minduel.competition_version (id) ON DELETE RESTRICT,
    CONSTRAINT fk_competition_question_question_version
        FOREIGN KEY (question_version_id) REFERENCES minduel.question_version (id) ON DELETE RESTRICT,
    CONSTRAINT ck_competition_question_weight CHECK (weight BETWEEN 0 AND 1)
);

CREATE INDEX idx_competition_question_question_version
    ON minduel.competition_question (question_version_id, competition_version_id);

COMMENT ON TABLE minduel.competition_question IS
    'Weighted governed question membership for a governed competition version.';
