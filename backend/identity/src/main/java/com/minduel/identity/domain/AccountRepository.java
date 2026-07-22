package com.minduel.identity.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AccountRepository {
    Account create(Account account);

    Account update(Account account);

    Optional<Account> findById(UUID accountId);

    List<Account> findByStatus(AccountStatus status);
}
