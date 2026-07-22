package com.minduel.consent.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class ConsentRecordEntityMappingTest {
    @Test
    void entityMapsEveryColumnExplicitlyInMinduelSchema() throws Exception {
        assertThat(ConsentRecordEntity.class).hasAnnotation(Entity.class);
        Table table = ConsentRecordEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("consent_record");
        assertThat(table.schema()).isEqualTo("minduel");

        assertColumn("id", "id");
        assertColumn("accountId", "account_id");
        assertColumn("consentType", "consent_type");
        assertColumn("policyDocumentId", "policy_document_id");
        assertColumn("decision", "decision");
        assertColumn("language", "language");
        assertColumn("recordedAt", "recorded_at");
        assertColumn("source", "source");
        assertColumn("evidenceJson", "evidence_json");
    }

    @Test
    void entityExposesNoMutationMethodsOrApiType() {
        assertThat(Arrays.stream(ConsentRecordEntity.class.getMethods()).map(Method::getName))
                .noneMatch(name -> name.startsWith("set") || name.equals("update") || name.equals("delete"));
        assertThat(ConsentRecordEntity.class.getPackageName()).endsWith(".infrastructure.persistence");
        assertThat(ConsentRecordEntity.class.getPackageName()).doesNotContain(".api");
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        Field field = ConsentRecordEntity.class.getDeclaredField(fieldName);
        Column column = field.getAnnotation(Column.class);
        assertThat(column.name()).isEqualTo(columnName);
        assertThat(column.updatable()).isFalse();
    }
}
