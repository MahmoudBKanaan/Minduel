package com.minduel.assessment.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Internal self-report response state; API responses use dedicated boundary records. */
@Entity
@Table(name = "assessment_response", schema = "minduel")
public class AssessmentResponseEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "progress_id", nullable = false, updatable = false)
    private UUID progressId;

    @Column(name = "item_id", nullable = false, updatable = false)
    private UUID itemId;

    @Column(name = "answer", nullable = false)
    private short answer;

    @Column(name = "client_command_id", nullable = false)
    private UUID clientCommandId;

    @Column(name = "answered_at", nullable = false, updatable = false)
    private Instant answeredAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AssessmentResponseEntity() {}

    public AssessmentResponseEntity(
            UUID id,
            UUID progressId,
            UUID itemId,
            short answer,
            UUID clientCommandId,
            Instant answeredAt,
            Instant updatedAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.progressId = Objects.requireNonNull(progressId, "progressId");
        this.itemId = Objects.requireNonNull(itemId, "itemId");
        this.answer = answer;
        this.clientCommandId = Objects.requireNonNull(clientCommandId, "clientCommandId");
        this.answeredAt = Objects.requireNonNull(answeredAt, "answeredAt");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
    }

    public UUID getId() {
        return id;
    }

    public UUID getProgressId() {
        return progressId;
    }

    public UUID getItemId() {
        return itemId;
    }

    public short getAnswer() {
        return answer;
    }

    public UUID getClientCommandId() {
        return clientCommandId;
    }

    public Instant getAnsweredAt() {
        return answeredAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
