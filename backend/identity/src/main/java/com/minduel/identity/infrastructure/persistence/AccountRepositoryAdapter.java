package com.minduel.identity.infrastructure.persistence;

import com.minduel.identity.domain.Account;
import com.minduel.identity.domain.AccountRepository;
import com.minduel.identity.domain.AccountStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class AccountRepositoryAdapter implements AccountRepository {
    private final SpringDataAccountRepository accounts;

    AccountRepositoryAdapter(SpringDataAccountRepository accounts) {
        this.accounts = accounts;
    }

    @Override
    @Transactional
    public Account create(Account account) {
        if (accounts.existsById(account.id())) {
            throw new DataIntegrityViolationException("Account identifier already exists");
        }
        AccountEntity entity =
                new AccountEntity(account.id(), account.status(), account.createdAt(), account.updatedAt());
        entity.synchronize(
                account.status(),
                account.updatedAt(),
                account.deletionRequestedAt().orElse(null),
                account.deletedAt().orElse(null));
        return toDomain(accounts.saveAndFlush(entity));
    }

    @Override
    @Transactional
    public Account update(Account account) {
        AccountEntity entity = accounts.findById(account.id())
                .orElseThrow(() -> new IllegalArgumentException("Account does not exist"));
        if (entity.getVersion() != account.version()) {
            throw new OptimisticLockingFailureException("Account version is stale");
        }
        entity.synchronize(
                account.status(),
                account.updatedAt(),
                account.deletionRequestedAt().orElse(null),
                account.deletedAt().orElse(null));
        return toDomain(accounts.saveAndFlush(entity));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Account> findById(UUID accountId) {
        return accounts.findById(accountId).map(AccountRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Account> findByStatus(AccountStatus status) {
        return accounts.findByStatusOrderByCreatedAtAsc(status.name()).stream()
                .map(AccountRepositoryAdapter::toDomain)
                .toList();
    }

    private static Account toDomain(AccountEntity entity) {
        return new Account(
                entity.getId(),
                entity.getStatus(),
                entity.getCreatedAt(),
                entity.getUpdatedAt(),
                Optional.ofNullable(entity.getDeletionRequestedAt()),
                Optional.ofNullable(entity.getDeletedAt()),
                entity.getVersion());
    }
}
