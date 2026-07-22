package com.minduel.profile.infrastructure.persistence;

import com.minduel.profile.domain.ProfileSetting;
import com.minduel.profile.domain.ProfileSettingRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class ProfileSettingRepositoryAdapter implements ProfileSettingRepository {
    private final SpringDataProfileSettingRepository settings;

    ProfileSettingRepositoryAdapter(SpringDataProfileSettingRepository settings) {
        this.settings = settings;
    }

    @Override
    @Transactional
    public ProfileSetting create(ProfileSetting setting) {
        ProfileSettingEntity entity = new ProfileSettingEntity(
                setting.id(),
                setting.accountId(),
                setting.fieldName(),
                setting.visible(),
                setting.matchingEnabled(),
                setting.updatedAt());
        return toDomain(settings.saveAndFlush(entity));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ProfileSetting> findByAccountAndField(UUID accountId, String fieldName) {
        return settings.findByAccountIdAndFieldName(accountId, fieldName)
                .map(ProfileSettingRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProfileSetting> findByAccount(UUID accountId) {
        return settings.findByAccountIdOrderByFieldNameAsc(accountId).stream()
                .map(ProfileSettingRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public boolean updateControls(ProfileSetting expectedCurrent, boolean visible, boolean matchingEnabled) {
        return settings.updateControlsIfCurrent(
                        expectedCurrent.id(),
                        expectedCurrent.accountId(),
                        expectedCurrent.updatedAt(),
                        visible,
                        matchingEnabled)
                == 1;
    }

    private static ProfileSetting toDomain(ProfileSettingEntity entity) {
        return new ProfileSetting(
                entity.getId(),
                entity.getAccountId(),
                entity.getFieldName(),
                entity.isVisible(),
                entity.isMatchingEnabled(),
                entity.getUpdatedAt());
    }
}
