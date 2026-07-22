CREATE TABLE minduel.question_affinity_target (
    question_version_id uuid PRIMARY KEY,
    values vector(32) NULL,
    neutral boolean NOT NULL,
    algorithm_version varchar(40) NOT NULL,
    CONSTRAINT fk_question_affinity_target_version
        FOREIGN KEY (question_version_id) REFERENCES minduel.question_version (id) ON DELETE RESTRICT,
    CONSTRAINT ck_question_affinity_target_vector_or_neutral CHECK (
        (neutral AND values IS NULL)
        OR (NOT neutral AND values IS NOT NULL AND vector_dims(values) = 32)
    ),
    CONSTRAINT ck_question_affinity_target_algorithm_version_not_blank
        CHECK (char_length(btrim(algorithm_version)) BETWEEN 1 AND 40)
);

COMMENT ON TABLE minduel.question_affinity_target IS
    'Question matching target represented by exactly 32 values or an explicitly approved neutral target.';
