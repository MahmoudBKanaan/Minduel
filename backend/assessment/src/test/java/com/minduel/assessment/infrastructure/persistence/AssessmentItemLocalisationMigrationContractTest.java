package com.minduel.assessment.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class AssessmentItemLocalisationMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V044__create_assessment_item_localisation.sql");

    @Test
    void migrationDefinesOneEnglishOrArabicLocalisationPerItem() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);

        assertThat(sql)
                .contains(
                        "create table minduel.assessment_item_localisation",
                        "assessment_item_id uuid not null",
                        "language char(2) not null",
                        "wording text not null",
                        "option_a text not null",
                        "option_b text not null",
                        "wording_hash char(64) not null",
                        "reviewed_by uuid null",
                        "unique (assessment_item_id, language)",
                        "language in ('en', 'ar')",
                        "wording_hash_sha256");
    }
}
