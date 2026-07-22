package com.minduel.profile.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import org.junit.jupiter.api.Test;

class BlockEdgeEntityMappingTest {
    @Test
    void entityMapsEveryBlockLifecycleColumnExplicitly() throws Exception {
        assertThat(BlockEdgeEntity.class).hasAnnotation(Entity.class);
        Table table = BlockEdgeEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("block_edge");
        assertThat(table.schema()).isEqualTo("minduel");

        assertColumn("id", "id");
        assertColumn("blockerAccountId", "blocker_account_id");
        assertColumn("blockedAccountId", "blocked_account_id");
        assertColumn("contextType", "context_type");
        assertColumn("contextId", "context_id");
        assertColumn("createdAt", "created_at");
        assertColumn("removedAt", "removed_at");
    }

    @Test
    void persistenceEntityIsNotAnApiContract() {
        assertThat(BlockEdgeEntity.class.getPackageName()).endsWith(".infrastructure.persistence");
        assertThat(BlockEdgeEntity.class.getPackageName()).doesNotContain(".api");
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        Field field = BlockEdgeEntity.class.getDeclaredField(fieldName);
        assertThat(field.getAnnotation(Column.class).name()).isEqualTo(columnName);
    }
}
