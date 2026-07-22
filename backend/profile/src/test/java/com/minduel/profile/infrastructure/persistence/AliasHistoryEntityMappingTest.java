package com.minduel.profile.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import org.hibernate.annotations.Immutable;
import org.junit.jupiter.api.Test;

class AliasHistoryEntityMappingTest {
    @Test
    void entityMapsOnlyEncryptedAliasHistoryColumns() throws Exception {
        assertThat(AliasHistoryEntity.class).hasAnnotation(Entity.class).hasAnnotation(Immutable.class);
        Table table = AliasHistoryEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("alias_history");
        assertThat(table.schema()).isEqualTo("minduel");

        assertColumn("id", "id");
        assertColumn("accountId", "account_id");
        assertColumn("aliasCiphertext", "alias_ciphertext");
        assertColumn("aliasLookupHash", "alias_lookup_hash");
        assertColumn("changedAt", "changed_at");
        assertColumn("reason", "reason");
        assertThat(AliasHistoryEntity.class.getDeclaredFields())
                .extracting(Field::getName)
                .doesNotContain("alias", "aliasPlaintext");
    }

    @Test
    void persistenceEntityIsNotAnApiContract() {
        assertThat(AliasHistoryEntity.class.getPackageName()).endsWith(".infrastructure.persistence");
        assertThat(AliasHistoryEntity.class.getPackageName()).doesNotContain(".api");
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        Field field = AliasHistoryEntity.class.getDeclaredField(fieldName);
        assertThat(field.getAnnotation(Column.class).name()).isEqualTo(columnName);
    }
}
