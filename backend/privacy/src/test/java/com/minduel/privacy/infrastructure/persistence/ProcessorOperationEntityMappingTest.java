package com.minduel.privacy.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProcessorOperationEntityMappingTest {
    @Test
    void mapsEveryProcessorOperationColumnExplicitly() throws Exception {
        assertThat(ProcessorOperationEntity.class).hasAnnotation(Entity.class);
        Table table = ProcessorOperationEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("processor_operation");
        assertThat(table.schema()).isEqualTo("minduel");
        for (Map.Entry<String, String> mapping : Map.of(
                        "id", "id",
                        "privacyRequestId", "privacy_request_id",
                        "processorKey", "processor_key",
                        "operation", "operation",
                        "status", "status",
                        "requestedAt", "requested_at",
                        "completedAt", "completed_at",
                        "evidenceRef", "evidence_ref")
                .entrySet()) {
            Field field = ProcessorOperationEntity.class.getDeclaredField(mapping.getKey());
            assertThat(field.getAnnotation(Column.class).name()).isEqualTo(mapping.getValue());
        }
    }

    @Test
    void enforcesTerminalInvariantsAndIsNotAnApiContract() {
        Instant requested = Instant.parse("2026-07-18T12:00:00Z");
        ProcessorOperationEntity entity = new ProcessorOperationEntity(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "livekit",
                "DELETE",
                "REQUESTED",
                requested,
                null,
                null);
        assertThat(entity.getStatus()).isEqualTo("REQUESTED");
        assertThatThrownBy(() -> new ProcessorOperationEntity(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "livekit",
                        "DELETE",
                        "COMPLETED",
                        requested,
                        null,
                        null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("completedAt");
        assertThat(ProcessorOperationEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }
}
