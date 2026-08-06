package com.minduel.profile.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.profile.domain.ProfileTextRules;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.lang.reflect.Field;
import org.junit.jupiter.api.Test;

class ParticipantProfileEntityMappingTest {
    @Test
    void entityMapsEveryColumnExplicitlyInMinduelSchema() throws Exception {
        assertThat(ParticipantProfileEntity.class).hasAnnotation(Entity.class);
        Table table = ParticipantProfileEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("participant_profile");
        assertThat(table.schema()).isEqualTo("minduel");

        assertColumn("accountId", "account_id");
        assertColumn("alias", "alias");
        assertColumn("aliasCanonical", "alias_canonical");
        assertColumn("avatarId", "avatar_id");
        assertColumn("bio", "bio");
        assertColumn("countryBand", "country_band");
        assertColumn("educationBand", "education_band");
        assertColumn("language", "language");
        assertColumn("version", "version");
        assertColumn("createdAt", "created_at");
        assertColumn("updatedAt", "updated_at");
        assertThat(ParticipantProfileEntity.class.getDeclaredField("version").getAnnotation(Version.class))
                .isNotNull();
    }

    @Test
    void applicationRulesEnforceAliasAndBioGraphemeLimits() {
        assertThat(ProfileTextRules.normalizeAlias("  Minduel   Player  ")).isEqualTo("Minduel Player");
        assertThat(ProfileTextRules.canonicalAlias("Minduel Player")).isEqualTo("minduel player");
        assertThatThrownBy(() -> ProfileTextRules.normalizeAlias("ab")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ProfileTextRules.normalizeBio("x".repeat(301)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void persistenceEntityIsNotAnApiContract() {
        assertThat(ParticipantProfileEntity.class.getPackageName()).endsWith(".infrastructure.persistence");
        assertThat(ParticipantProfileEntity.class.getPackageName()).doesNotContain(".api");
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        Field field = ParticipantProfileEntity.class.getDeclaredField(fieldName);
        assertThat(field.getAnnotation(Column.class).name()).isEqualTo(columnName);
    }
}
