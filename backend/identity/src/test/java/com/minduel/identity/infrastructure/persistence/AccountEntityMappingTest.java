package com.minduel.identity.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.lang.reflect.Field;
import org.junit.jupiter.api.Test;

class AccountEntityMappingTest {
    @Test
    void entityUsesExplicitMinduelTableAndColumnMappings() throws Exception {
        assertThat(AccountEntity.class).hasAnnotation(Entity.class);
        Table table = AccountEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("account");
        assertThat(table.schema()).isEqualTo("minduel");

        assertColumn("id", "id");
        assertColumn("status", "status");
        assertColumn("createdAt", "created_at");
        assertColumn("updatedAt", "updated_at");
        assertColumn("deletionRequestedAt", "deletion_requested_at");
        assertColumn("deletedAt", "deleted_at");
        assertColumn("version", "version");
        assertThat(AccountEntity.class.getDeclaredField("version").isAnnotationPresent(Version.class))
                .isTrue();
    }

    @Test
    void persistenceEntityIsNotAnApiType() {
        assertThat(AccountEntity.class.getPackageName()).endsWith(".infrastructure.persistence");
        assertThat(AccountEntity.class.getPackageName()).doesNotContain(".api");
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        Field field = AccountEntity.class.getDeclaredField(fieldName);
        assertThat(field.getAnnotation(Column.class).name()).isEqualTo(columnName);
    }
}
