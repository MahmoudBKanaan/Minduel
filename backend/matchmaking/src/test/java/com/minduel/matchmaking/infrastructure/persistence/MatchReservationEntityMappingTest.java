package com.minduel.matchmaking.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.lang.reflect.Field;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.junit.jupiter.api.Test;

class MatchReservationEntityMappingTest {
    @Test
    void entityMapsEveryReservationColumnExplicitly() throws Exception {
        assertThat(MatchReservationEntity.class).hasAnnotation(Entity.class);
        Table table = MatchReservationEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("match_reservation");
        assertThat(table.schema()).isEqualTo("minduel");
        assertColumn("id", "id");
        assertColumn("accountAId", "account_a_id");
        assertColumn("accountBId", "account_b_id");
        assertColumn("mode", "mode");
        assertColumn("language", "language");
        assertColumn("competitionVersionId", "competition_version_id");
        assertColumn("algorithmVersion", "algorithm_version");
        assertColumn("scoreComponents", "score_components");
        assertColumn("leaseVersion", "lease_version");
        assertColumn("reservedAt", "reserved_at");
        assertColumn("expiresAt", "expires_at");
        assertColumn("state", "state");
        assertColumn("accountADecision", "account_a_decision");
        assertColumn("accountBDecision", "account_b_decision");
        assertThat(field("scoreComponents").getAnnotation(JdbcTypeCode.class).value())
                .isEqualTo(SqlTypes.JSON);
        assertThat(field("leaseVersion").getAnnotation(Version.class)).isNotNull();
    }

    @Test
    void persistenceEntityIsNotAnApiContract() {
        assertThat(MatchReservationEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        assertThat(field(fieldName).getAnnotation(Column.class).name()).isEqualTo(columnName);
    }

    private static Field field(String name) throws NoSuchFieldException {
        return MatchReservationEntity.class.getDeclaredField(name);
    }
}
