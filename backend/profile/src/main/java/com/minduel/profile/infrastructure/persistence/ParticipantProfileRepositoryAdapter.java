package com.minduel.profile.infrastructure.persistence;

import com.minduel.profile.domain.ParticipantProfile;
import com.minduel.profile.domain.ParticipantProfileRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class ParticipantProfileRepositoryAdapter implements ParticipantProfileRepository {
    private final SpringDataParticipantProfileRepository profiles;

    ParticipantProfileRepositoryAdapter(SpringDataParticipantProfileRepository profiles) {
        this.profiles = profiles;
    }

    @Override
    @Transactional
    public ParticipantProfile create(ParticipantProfile profile) {
        ParticipantProfileEntity entity = new ParticipantProfileEntity(
                profile.accountId(),
                profile.alias(),
                profile.aliasCanonical(),
                profile.avatarId(),
                profile.bio().orElse(null),
                profile.countryBand().orElse(null),
                profile.educationBand().orElse(null),
                profile.language(),
                profile.createdAt(),
                profile.updatedAt());
        return toDomain(profiles.saveAndFlush(entity));
    }

    @Override
    @Transactional
    public ParticipantProfile update(ParticipantProfile profile) {
        ParticipantProfileEntity entity = profiles.findByAccountId(profile.accountId())
                .orElseThrow(() -> new IllegalArgumentException("Participant profile does not exist"));
        if (entity.getVersion() != profile.version()) {
            throw new OptimisticLockingFailureException("Participant profile version is stale");
        }
        entity.synchronize(
                profile.alias(),
                profile.aliasCanonical(),
                profile.avatarId(),
                profile.bio().orElse(null),
                profile.countryBand().orElse(null),
                profile.educationBand().orElse(null),
                profile.language(),
                profile.updatedAt());
        return toDomain(profiles.saveAndFlush(entity));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ParticipantProfile> findByAccountId(UUID accountId) {
        return profiles.findByAccountId(accountId).map(ParticipantProfileRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ParticipantProfile> findByCanonicalAlias(String aliasCanonical) {
        return profiles.findByAliasCanonical(aliasCanonical).map(ParticipantProfileRepositoryAdapter::toDomain);
    }

    private static ParticipantProfile toDomain(ParticipantProfileEntity entity) {
        return new ParticipantProfile(
                entity.getAccountId(),
                entity.getAlias(),
                entity.getAliasCanonical(),
                entity.getAvatarId(),
                Optional.ofNullable(entity.getBio()),
                Optional.ofNullable(entity.getCountryBand()),
                Optional.ofNullable(entity.getEducationBand()),
                entity.getLanguage(),
                entity.getVersion(),
                entity.getCreatedAt(),
                entity.getUpdatedAt());
    }
}
