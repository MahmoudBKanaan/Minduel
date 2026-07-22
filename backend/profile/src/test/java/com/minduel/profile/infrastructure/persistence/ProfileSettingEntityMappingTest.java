package com.minduel.profile.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import org.junit.jupiter.api.Test;

class ProfileSettingEntityMappingTest {
    @Test
    void entityMapsVisibilityAndMatchingPermissionSeparately() throws Exception {
        assertThat(ProfileSettingEntity.class).hasAnnotation(Entity.class);
        Table table = ProfileSettingEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("profile_setting");
        assertThat(table.schema()).isEqualTo("minduel");

        assertColumn("id", "id");
        assertColumn("accountId", "account_id");
        assertColumn("fieldName", "field_name");
        assertColumn("visible", "visible");
        assertColumn("matchingEnabled", "matching_enabled");
        assertColumn("updatedAt", "updated_at");
    }

    @Test
    void persistenceEntityIsNotAnApiContract() {
        assertThat(ProfileSettingEntity.class.getPackageName()).endsWith(".infrastructure.persistence");
        assertThat(ProfileSettingEntity.class.getPackageName()).doesNotContain(".api");
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        Field field = ProfileSettingEntity.class.getDeclaredField(fieldName);
        assertThat(field.getAnnotation(Column.class).name()).isEqualTo(columnName);
    }
}
