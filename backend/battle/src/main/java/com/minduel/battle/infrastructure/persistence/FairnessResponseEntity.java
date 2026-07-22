package com.minduel.battle.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Internal immutable fairness response; never return this persistence entity from an API. */
@Entity
@Table(name = "fairness_response", schema = "minduel")
public class FairnessResponseEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "peer_score_id", nullable = false, updatable = false)
    private UUID peerScoreId;

    @Column(name = "recipient_participant_id", nullable = false, updatable = false)
    private UUID recipientParticipantId;

    @Column(name = "response", nullable = false, updatable = false, length = 20)
    private String response;

    @Column(name = "client_command_id", updatable = false)
    private UUID clientCommandId;

    @Column(name = "submitted_at", nullable = false, updatable = false)
    private Instant submittedAt;

    @Column(name = "strike_generated", nullable = false, updatable = false)
    private boolean strikeGenerated;

    protected FairnessResponseEntity() {}

    public FairnessResponseEntity(
            UUID id,
            UUID peerScoreId,
            UUID recipientParticipantId,
            String response,
            UUID clientCommandId,
            Instant submittedAt,
            boolean strikeGenerated) {
        this.id = Objects.requireNonNull(id, "id");
        this.peerScoreId = Objects.requireNonNull(peerScoreId, "peerScoreId");
        this.recipientParticipantId = Objects.requireNonNull(recipientParticipantId, "recipientParticipantId");
        this.response = Objects.requireNonNull(response, "response");
        this.clientCommandId = clientCommandId;
        this.submittedAt = Objects.requireNonNull(submittedAt, "submittedAt");
        this.strikeGenerated = strikeGenerated;
    }

    public UUID getId() {
        return id;
    }

    public UUID getPeerScoreId() {
        return peerScoreId;
    }

    public UUID getRecipientParticipantId() {
        return recipientParticipantId;
    }

    public String getResponse() {
        return response;
    }

    public UUID getClientCommandId() {
        return clientCommandId;
    }

    public Instant getSubmittedAt() {
        return submittedAt;
    }

    public boolean isStrikeGenerated() {
        return strikeGenerated;
    }
}
