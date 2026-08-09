package com.minduel.administration.infrastructure.persistence;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface SpringDataAdminSessionRepository extends JpaRepository<AdminSessionEntity, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AdminSessionEntity> findByTokenHash(String tokenHash);

    List<AdminSessionEntity> findByIdentityIdOrderByCreatedAtDesc(UUID identityId);
}
