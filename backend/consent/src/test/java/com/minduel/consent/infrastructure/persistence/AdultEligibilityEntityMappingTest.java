package com.minduel.consent.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class AdultEligibilityEntityMappingTest {
    @Test
    void entityMapsOnlyEligibilityEvidenceColumns() throws Exception {
        assertThat(AdultEligibilityEntity.class).hasAnnotation(Entity.class);
        Table table = AdultEligibilityEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("adult_eligibility");
        assertThat(table.schema()).isEqualTo("minduel");

        assertColumn("accountId", "account_id");
        assertColumn("eligible", "eligible");
        assertColumn("method", "method");
        assertColumn("verifiedAt", "verified_at");
        assertColumn("expiresAt", "expires_at");
        assertColumn("evidenceReference", "evidence_reference");
    }

    @Test
    void entityContainsNoBirthDateFieldAndIsNotAnApiContract() {
        assertThat(Arrays.stream(AdultEligibilityEntity.class.getDeclaredFields())
                        .map(Field::getName))
                .noneMatch(name -> name.equalsIgnoreCase("birthDate")
                        || name.equalsIgnoreCase("dateOfBirth")
                        || name.equalsIgnoreCase("dob"));
        assertThat(AdultEligibilityEntity.class.getPackageName()).endsWith(".infrastructure.persistence");
        assertThat(AdultEligibilityEntity.class.getPackageName()).doesNotContain(".api");
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        Field field = AdultEligibilityEntity.class.getDeclaredField(fieldName);
        assertThat(field.getAnnotation(Column.class).name()).isEqualTo(columnName);
    }
}
