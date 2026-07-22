package com.minduel.catalogue.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import java.util.UUID;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.junit.jupiter.api.Test;

class QuestionAffinityTargetEntityMappingTest {
    @Test
    void entityMapsEveryTargetColumnAndVectorTypeExplicitly() throws Exception {
        assertThat(QuestionAffinityTargetEntity.class).hasAnnotation(Entity.class);
        assertThat(QuestionAffinityTargetEntity.class).hasAnnotation(Immutable.class);
        Table table = QuestionAffinityTargetEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("question_affinity_target");
        assertThat(table.schema()).isEqualTo("minduel");
        assertColumn("questionVersionId", "question_version_id");
        assertColumn("values", "values");
        assertColumn("neutral", "neutral");
        assertColumn("algorithmVersion", "algorithm_version");
        assertThat(field("values").getAnnotation(JdbcTypeCode.class).value()).isEqualTo(SqlTypes.VECTOR);
    }

    @Test
    void constructorEnforcesVectorOrNeutralExclusivity() {
        UUID versionId = UUID.randomUUID();
        assertThat(new QuestionAffinityTargetEntity(versionId, null, true, "target-v1").isNeutral())
                .isTrue();
        assertThat(new QuestionAffinityTargetEntity(versionId, new float[32], false, "target-v1")
                        .getValues())
                .hasSize(32);
        assertThatThrownBy(() -> new QuestionAffinityTargetEntity(versionId, new float[32], true, "target-v1"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new QuestionAffinityTargetEntity(versionId, null, false, "target-v1"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new QuestionAffinityTargetEntity(versionId, new float[31], false, "target-v1"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void persistenceEntityIsNotAnApiContract() {
        assertThat(QuestionAffinityTargetEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        assertThat(field(fieldName).getAnnotation(Column.class).name()).isEqualTo(columnName);
    }

    private static Field field(String name) throws NoSuchFieldException {
        return QuestionAffinityTargetEntity.class.getDeclaredField(name);
    }
}
