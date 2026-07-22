package com.minduel.safety.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PairExclusionEntityMappingTest {
    @Test
    void mapsEveryPairExclusionColumnExplicitly() throws Exception {
        assertThat(PairExclusionEntity.class).hasAnnotation(Entity.class);
        Table table = PairExclusionEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("pair_exclusion");
        assertThat(table.schema()).isEqualTo("minduel");
        for (Map.Entry<String, String> mapping : Map.of(
                        "id", "id",
                        "accountLow", "account_low",
                        "accountHigh", "account_high",
                        "sourceCaseId", "source_case_id",
                        "active", "active",
                        "createdAt", "created_at",
                        "expiresAt", "expires_at")
                .entrySet()) {
            Field field = PairExclusionEntity.class.getDeclaredField(mapping.getKey());
            assertThat(field.getAnnotation(Column.class).name()).isEqualTo(mapping.getValue());
        }
    }

    @Test
    void entityIsNotAnApiContractAndConstructorRequiresCanonicalFields() {
        UUID low = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID high = UUID.fromString("00000000-0000-0000-0000-000000000002");
        PairExclusionEntity entity = new PairExclusionEntity(
                UUID.randomUUID(),
                low,
                high,
                UUID.randomUUID(),
                true,
                Instant.parse("2026-07-18T12:00:00Z"),
                null);
        assertThat(entity.getAccountLow()).isEqualTo(low);
        assertThat(entity.getAccountHigh()).isEqualTo(high);
        assertThat(entity.isActive()).isTrue();
        assertThat(entity.getExpiresAt()).isNull();
        assertThat(PairExclusionEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }
}
