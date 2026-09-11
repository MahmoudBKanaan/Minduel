package com.minduel.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.catalogue.infrastructure.importer.CatalogueImporter;
import java.util.Locale;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

@Configuration(proxyBeanMethods = false)
class CatalogueImportRuntimeConfig {
    @Bean
    CatalogueImporter catalogueImporter(ObjectMapper mapper, JdbcTemplate jdbc) {
        return new CatalogueImporter(mapper, (kind, stableKey, language, versionLabel, contentHash) -> {
            String sql =
                    switch (kind.toUpperCase(Locale.ROOT)) {
                        case "COMPETITION" ->
                            "SELECT count(*) FROM minduel.competition c "
                                    + "JOIN minduel.competition_version v ON v.competition_id=c.id "
                                    + "WHERE c.stable_key=? AND v.language=? AND v.content_hash<>?";
                        case "QUESTION" ->
                            "SELECT count(*) FROM minduel.question q "
                                    + "JOIN minduel.question_version v ON v.question_id=q.id "
                                    + "WHERE q.stable_key=? AND v.language=? AND v.content_hash<>?";
                        default -> throw new IllegalArgumentException("Unknown catalogue import kind");
                    };
            Integer count = jdbc.queryForObject(sql, Integer.class, stableKey, language, contentHash);
            return count != null && count > 0;
        });
    }
}
