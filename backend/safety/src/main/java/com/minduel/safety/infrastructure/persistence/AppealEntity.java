package com.minduel.safety.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Internal appeal row containing encrypted statements; never return this entity from an API. */
@Entity
@Table(name = "appeal", schema = "minduel")
public class AppealEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "moderation_action_id", nullable = false, updatable = false)
    private UUID moderationActionId;

    @Column(name = "appellant_account_id", nullable = false, updatable = false)
    private UUID appellantAccountId;

    @Column(name = "statement_ciphertext", nullable = false, updatable = false)
    private byte[] statementCiphertext;

    @Column(name = "state", nullable = false, length = 30)
    private String state;

    @Column(name = "reviewer_id")
    private UUID reviewerId;

    @Column(name = "submitted_at", nullable = false, updatable = false)
    private Instant submittedAt;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "decision", length = 30)
    private String decision;

    protected AppealEntity() {}

    public AppealEntity(
            UUID id,
            UUID moderationActionId,
            UUID appellantAccountId,
            byte[] statementCiphertext,
            String state,
            UUID reviewerId,
            Instant submittedAt,
            Instant decidedAt,
            String decision) {
        this.id = Objects.requireNonNull(id, "id");
        this.moderationActionId = Objects.requireNonNull(moderationActionId, "moderationActionId");
        this.appellantAccountId = Objects.requireNonNull(appellantAccountId, "appellantAccountId");
        this.statementCiphertext = Objects.requireNonNull(statementCiphertext, "statementCiphertext")
                .clone();
        this.state = Objects.requireNonNull(state, "state");
        this.reviewerId = reviewerId;
        this.submittedAt = Objects.requireNonNull(submittedAt, "submittedAt");
        this.decidedAt = decidedAt;
        this.decision = decision;
    }

    public UUID getId() {
        return id;
    }

    public UUID getModerationActionId() {
        return moderationActionId;
    }

    public UUID getAppellantAccountId() {
        return appellantAccountId;
    }

    public byte[] getStatementCiphertext() {
        return statementCiphertext.clone();
    }

    public String getState() {
        return state;
    }

    public UUID getReviewerId() {
        return reviewerId;
    }

    public Instant getSubmittedAt() {
        return submittedAt;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public String getDecision() {
        return decision;
    }
}
