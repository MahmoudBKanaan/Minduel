package com.minduel.consent.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import org.junit.jupiter.api.Test;

class PolicyLocalisationEntityMappingTest {
    @Test
    void entityMapsEveryColumnExplicitlyInMinduelSchema() throws Exception {
        assertThat(PolicyLocalisationEntity.class).hasAnnotation(Entity.class);
        Table table = PolicyLocalisationEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("policy_localisation");
        assertThat(table.schema()).isEqualTo("minduel");

        assertColumn("id", "id");
        assertColumn("policyDocumentId", "policy_document_id");
        assertColumn("language", "language");
        assertColumn("title", "title");
        assertColumn("body", "body");
        assertColumn("bodyHash", "body_hash");
    }

    @Test
    void persistenceEntityIsNotAnApiContract() {
        assertThat(PolicyLocalisationEntity.class.getPackageName()).endsWith(".infrastructure.persistence");
        assertThat(PolicyLocalisationEntity.class.getPackageName()).doesNotContain(".api");
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        Field field = PolicyLocalisationEntity.class.getDeclaredField(fieldName);
        assertThat(field.getAnnotation(Column.class).name()).isEqualTo(columnName);
    }
}
