package com.minduel.profile.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal avatar persistence mechanism; domain callers use AvatarRepository. */
interface SpringDataAvatarRepository extends Repository<AvatarEntity, UUID> {
    Optional<AvatarEntity> findById(UUID id);

    AvatarEntity saveAndFlush(AvatarEntity avatar);

    Optional<AvatarEntity> findByIdAndVersion(UUID id, int version);

    List<AvatarEntity> findByLifecycleOrderByVersionDesc(String lifecycle);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update AvatarEntity avatar
               set avatar.lifecycle = 'ACTIVE'
             where avatar.id = :avatarId
               and avatar.version = :version
               and avatar.lifecycle = 'DRAFT'
            """)
    int activateDraft(@Param("avatarId") UUID avatarId, @Param("version") int version);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update AvatarEntity avatar
               set avatar.lifecycle = 'RETIRED'
             where avatar.id = :avatarId
               and avatar.version = :version
               and avatar.lifecycle = 'ACTIVE'
            """)
    int retireActive(@Param("avatarId") UUID avatarId, @Param("version") int version);
}
