package com.minduel.application.infrastructure;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** PostgreSQL state for bounded email challenges and private account credentials. */
@Repository
public class EmailAccountStore {
    private final JdbcTemplate jdbc;

    public EmailAccountStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void lockEmail(byte[] emailHash) {
        long key = java.nio.ByteBuffer.wrap(emailHash).getLong();
        jdbc.query("SELECT pg_advisory_xact_lock(?)", rs -> {}, key);
    }

    public Optional<Challenge> challenge(byte[] emailHash, String purpose) {
        return jdbc
                .query(
                        "SELECT * FROM minduel.email_verification_challenge WHERE email_hash=? AND purpose=? FOR UPDATE",
                        (rs, row) -> new Challenge(
                                rs.getObject("id", UUID.class),
                                rs.getBytes("code_hash"),
                                rs.getTimestamp("expires_at").toInstant(),
                                rs.getTimestamp("sent_at").toInstant(),
                                rs.getInt("attempts"),
                                rs.getTimestamp("consumed_at") != null),
                        emailHash,
                        purpose)
                .stream()
                .findFirst();
    }

    public void saveChallenge(UUID id, byte[] emailHash, String purpose, byte[] hash, Instant now, Instant expiry) {
        jdbc.update("""
                INSERT INTO minduel.email_verification_challenge(id,email_hash,purpose,code_hash,expires_at,sent_at)
                VALUES (?,?,?,?,?,?) ON CONFLICT(email_hash,purpose) DO UPDATE
                SET id=EXCLUDED.id,code_hash=EXCLUDED.code_hash,expires_at=EXCLUDED.expires_at,
                    sent_at=EXCLUDED.sent_at,attempts=0,consumed_at=NULL
                """, id, emailHash, purpose, hash, Timestamp.from(expiry), Timestamp.from(now));
    }

    public void failedAttempt(UUID id) {
        jdbc.update("UPDATE minduel.email_verification_challenge SET attempts=LEAST(attempts+1,5) WHERE id=?", id);
    }

    public void consume(UUID id, Instant now) {
        jdbc.update(
                "UPDATE minduel.email_verification_challenge SET consumed_at=? WHERE id=?", Timestamp.from(now), id);
    }

    public Optional<Credential> credential(byte[] emailHash) {
        return jdbc
                .query(
                        "SELECT account_id,password_hash FROM minduel.email_password_credential WHERE email_hash=?",
                        (rs, row) ->
                                new Credential(rs.getObject("account_id", UUID.class), rs.getString("password_hash")),
                        emailHash)
                .stream()
                .findFirst();
    }

    public void register(
            UUID accountId,
            byte[] emailHash,
            byte[] emailCipher,
            String passwordHash,
            byte[] nameCipher,
            String sex,
            String ageBand,
            Instant now) {
        jdbc.update(
                """
                INSERT INTO minduel.email_password_credential(account_id,email_hash,email_ciphertext,password_hash,
                    name_ciphertext,sex,age_band,created_at,password_changed_at) VALUES(?,?,?,?,?,?,?,?,?)
                """,
                accountId,
                emailHash,
                emailCipher,
                passwordHash,
                nameCipher,
                sex,
                ageBand,
                Timestamp.from(now),
                Timestamp.from(now));
    }

    public void changePassword(UUID accountId, String hash, Instant now) {
        jdbc.update(
                "UPDATE minduel.email_password_credential SET password_hash=?,password_changed_at=? WHERE account_id=?",
                hash,
                Timestamp.from(now),
                accountId);
    }

    public record Challenge(
            UUID id, byte[] codeHash, Instant expiresAt, Instant sentAt, int attempts, boolean consumed) {}

    public record Credential(UUID accountId, String passwordHash) {}
}
