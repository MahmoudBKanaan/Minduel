package com.minduel.identity.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Internal persistence mechanism; callers use the domain AccountRepository port. */
interface SpringDataAccountRepository extends Repository<AccountEntity, UUID> {
    boolean existsById(UUID id);

    Optional<AccountEntity> findById(UUID id);

    List<AccountEntity> findByStatusOrderByCreatedAtAsc(String status);

    AccountEntity saveAndFlush(AccountEntity account);
}
