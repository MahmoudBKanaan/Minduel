package com.minduel.notification.infrastructure.persistence;

import com.minduel.notification.domain.NotificationPreference;
import com.minduel.notification.domain.NotificationPreferenceRepository;
import jakarta.persistence.EntityManager;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class NotificationPreferenceRepositoryAdapter implements NotificationPreferenceRepository {
    private final SpringDataNotificationPreferenceRepository preferences;
    private final EntityManager entityManager;

    NotificationPreferenceRepositoryAdapter(
            SpringDataNotificationPreferenceRepository preferences, EntityManager entityManager) {
        this.preferences = preferences;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public NotificationPreference create(NotificationPreference preference) {
        NotificationPreferenceEntity entity = new NotificationPreferenceEntity(
                preference.accountId(),
                preference.matchEnabled(),
                preference.securityEnabled(),
                preference.moderationEnabled(),
                preference.operationsEnabled(),
                preference.marketingEnabled(),
                preference.version(),
                preference.updatedAt());
        try {
            entityManager.persist(entity);
            entityManager.flush();
        } catch (RuntimeException exception) {
            throw new DataIntegrityViolationException(
                    "Notification preference already exists or is invalid", exception);
        }
        return toDomain(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<NotificationPreference> findByAccountId(UUID accountId) {
        return preferences.findById(accountId).map(NotificationPreferenceRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional
    public boolean update(
            UUID accountId,
            long expectedVersion,
            boolean matchEnabled,
            boolean securityEnabled,
            boolean moderationEnabled,
            boolean operationsEnabled,
            boolean marketingEnabled) {
        if (!securityEnabled) {
            return false;
        }
        return preferences.updateIfCurrent(
                        accountId,
                        expectedVersion,
                        matchEnabled,
                        securityEnabled,
                        moderationEnabled,
                        operationsEnabled,
                        marketingEnabled)
                == 1;
    }

    private static NotificationPreference toDomain(NotificationPreferenceEntity entity) {
        return new NotificationPreference(
                entity.getAccountId(),
                entity.isMatchEnabled(),
                entity.isSecurityEnabled(),
                entity.isModerationEnabled(),
                entity.isOperationsEnabled(),
                entity.isMarketingEnabled(),
                entity.getVersion(),
                entity.getUpdatedAt());
    }
}
