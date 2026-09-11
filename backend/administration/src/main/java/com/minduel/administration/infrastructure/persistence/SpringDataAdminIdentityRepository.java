package com.minduel.administration.infrastructure.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SpringDataAdminIdentityRepository extends JpaRepository<AdminIdentityEntity, UUID> {
    Optional<AdminIdentityEntity> findByIssuerAndSubject(String issuer, String subject);
}
