package com.minduel.catalogue.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class QuestionAffinityTargetMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V058__create_question_affinity_target.sql");

    @Test
    void migrationRequiresExactly32ValuesOrExplicitNeutralState() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.question_affinity_target",
                        "question_version_id uuid primary key",
                        "values vector(32) null",
                        "neutral boolean not null",
                        "algorithm_version varchar(40) not null",
                        "references minduel.question_version (id) on delete restrict",
                        "neutral and values is null",
                        "not neutral and values is not null and vector_dims(values) = 32",
                        "ck_question_affinity_target_algorithm_version_not_blank");
    }
}
