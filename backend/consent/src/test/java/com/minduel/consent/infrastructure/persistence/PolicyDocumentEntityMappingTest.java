package com.minduel.consent.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PolicyDocumentEntityMappingTest {
    @Test
    void entityMapsEveryColumnExplicitlyInMinduelSchema() throws Exception {
        assertThat(PolicyDocumentEntity.class).hasAnnotation(Entity.class);
        Table table = PolicyDocumentEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("policy_document");
        assertThat(table.schema()).isEqualTo("minduel");

        assertColumn("id", "id");
        assertColumn("policyType", "policy_type");
        assertColumn("version", "version");
        assertColumn("lifecycle", "lifecycle");
        assertColumn("publishedAt", "published_at");
        assertColumn("effectiveAt", "effective_at");
        assertColumn("contentHash", "content_hash");
        assertColumn("createdBy", "created_by");
        assertColumn("approvedBy", "approved_by");
    }

    @Test
    void creatorCannotApproveOwnPolicy() {
        UUID actor = UUID.randomUUID();

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new PolicyDocumentEntity(
                        UUID.randomUUID(),
                        "PRIVACY",
                        "1.0",
                        "APPROVED",
                        null,
                        null,
                        "a".repeat(64),
                        actor,
                        actor))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void persistenceEntityIsNotAnApiContract() {
        assertThat(PolicyDocumentEntity.class.getPackageName()).endsWith(".infrastructure.persistence");
        assertThat(PolicyDocumentEntity.class.getPackageName()).doesNotContain(".api");
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        Field field = PolicyDocumentEntity.class.getDeclaredField(fieldName);
        assertThat(field.getAnnotation(Column.class).name()).isEqualTo(columnName);
    }
}
