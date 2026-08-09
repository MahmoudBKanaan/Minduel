package com.minduel.administration.security;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class AdminSessionMigrationContractTest {
    @Test
    void migrationOwnsIdentityRolesAndDurableSessionSchema() throws Exception {
        Path root = findRoot();
        String sql = Files.readString(root.resolve(
                "application/src/main/resources/db/migration/V158__admin_identity_and_session_boundary.sql"));
        for (String required : new String[] {
            "CREATE TABLE IF NOT EXISTS minduel.local_admin_identity",
            "CREATE TABLE IF NOT EXISTS minduel.local_admin_role",
            "CREATE TABLE minduel.admin_session",
            "token_hash varchar(64)",
            "inactivity_expires_at",
            "step_up_expires_at",
            "revoked_at"
        }) {
            assertTrue(sql.contains(required), required);
        }
    }

    private static Path findRoot() {
        Path current = Path.of("").toAbsolutePath();
        while (current != null) {
            if (Files.isDirectory(current.resolve("application"))
                    && Files.isDirectory(current.resolve("administration"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("backend root not found");
    }
}
