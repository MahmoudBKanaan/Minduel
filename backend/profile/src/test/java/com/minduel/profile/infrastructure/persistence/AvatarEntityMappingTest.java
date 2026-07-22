package com.minduel.profile.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import org.junit.jupiter.api.Test;

class AvatarEntityMappingTest {
    @Test
    void entityMapsEveryColumnExplicitlyInMinduelSchema() throws Exception {
        assertThat(AvatarEntity.class).hasAnnotation(Entity.class);
        Table table = AvatarEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("avatar");
        assertThat(table.schema()).isEqualTo("minduel");

        assertColumn("id", "id");
        assertColumn("version", "version");
        assertColumn("assetKey", "asset_key");
        assertColumn("altEn", "alt_en");
        assertColumn("altAr", "alt_ar");
        assertColumn("lifecycle", "lifecycle");
        assertColumn("licenceRef", "licence_ref");
        assertColumn("contentHash", "content_hash");
    }

    @Test
    void persistenceEntityIsNotAnApiContractAndContentVersionIsNotJpaLockVersion() throws Exception {
        assertThat(AvatarEntity.class.getPackageName()).endsWith(".infrastructure.persistence");
        assertThat(AvatarEntity.class.getPackageName()).doesNotContain(".api");
        assertThat(AvatarEntity.class.getDeclaredField("version").getAnnotations())
                .noneMatch(annotation -> annotation.annotationType().getName().equals("jakarta.persistence.Version"));
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        Field field = AvatarEntity.class.getDeclaredField(fieldName);
        assertThat(field.getAnnotation(Column.class).name()).isEqualTo(columnName);
    }
}
