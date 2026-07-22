package com.minduel.profile.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal profile-control persistence mechanism; domain callers use ProfileSettingRepository. */
interface SpringDataProfileSettingRepository extends Repository<ProfileSettingEntity, UUID> {
    ProfileSettingEntity saveAndFlush(ProfileSettingEntity setting);

    Optional<ProfileSettingEntity> findByAccountIdAndFieldName(UUID accountId, String fieldName);

    List<ProfileSettingEntity> findByAccountIdOrderByFieldNameAsc(UUID accountId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.profile_setting
               SET visible = :visible,
                   matching_enabled = :matchingEnabled,
                   updated_at = CURRENT_TIMESTAMP
             WHERE id = :settingId
               AND account_id = :accountId
               AND updated_at = :expectedUpdatedAt
            """, nativeQuery = true)
    int updateControlsIfCurrent(
            @Param("settingId") UUID settingId,
            @Param("accountId") UUID accountId,
            @Param("expectedUpdatedAt") Instant expectedUpdatedAt,
            @Param("visible") boolean visible,
            @Param("matchingEnabled") boolean matchingEnabled);
}
