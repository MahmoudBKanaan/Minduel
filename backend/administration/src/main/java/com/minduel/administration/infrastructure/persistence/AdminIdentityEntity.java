package com.minduel.administration.infrastructure.persistence;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "local_admin_identity", schema = "minduel")
public class AdminIdentityEntity {
    @Id
    private UUID id;

    @Column(nullable = false, length = 255)
    private String issuer;

    @Column(nullable = false, length = 255)
    private String subject;

    @Column(name = "display_name", nullable = false, length = 120)
    private String displayName;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(
            name = "local_admin_role",
            schema = "minduel",
            joinColumns = @JoinColumn(name = "admin_identity_id"))
    @Column(name = "role", nullable = false, length = 40)
    private Set<String> roles = new LinkedHashSet<>();

    protected AdminIdentityEntity() {}

    public AdminIdentityEntity(
            UUID id,
            String issuer,
            String subject,
            String displayName,
            boolean active,
            Instant createdAt,
            Set<String> roles) {
        this.id = java.util.Objects.requireNonNull(id, "id");
        this.issuer = java.util.Objects.requireNonNull(issuer, "issuer");
        this.subject = java.util.Objects.requireNonNull(subject, "subject");
        this.displayName = java.util.Objects.requireNonNull(displayName, "displayName");
        this.active = active;
        this.createdAt = java.util.Objects.requireNonNull(createdAt, "createdAt");
        this.roles = new LinkedHashSet<>(roles);
    }

    public UUID getId() {
        return id;
    }

    public String getIssuer() {
        return issuer;
    }

    public String getSubject() {
        return subject;
    }

    public String getDisplayName() {
        return displayName;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Set<String> getRoles() {
        return Set.copyOf(roles);
    }
}
