package com.minduel.profile.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProfileSettingRepository {
    ProfileSetting create(ProfileSetting setting);

    Optional<ProfileSetting> findByAccountAndField(UUID accountId, String fieldName);

    List<ProfileSetting> findByAccount(UUID accountId);

    boolean updateControls(ProfileSetting expectedCurrent, boolean visible, boolean matchingEnabled);
}
