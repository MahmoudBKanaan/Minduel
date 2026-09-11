package com.minduel.profile.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.minduel.profile.application.port.AliasCryptoPort;
import com.minduel.profile.application.port.ProfileAuditPort;
import com.minduel.profile.application.port.ProfileIdempotencyPort;
import com.minduel.profile.domain.AliasHistoryRepository;
import com.minduel.profile.domain.AvatarRepository;
import com.minduel.profile.domain.ContentBoundaryRepository;
import com.minduel.profile.domain.ParticipantProfile;
import com.minduel.profile.domain.ParticipantProfileRepository;
import com.minduel.profile.domain.ProfileSettingRepository;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class FirstProfileCreationTest {
    @Test
    void firstContinueCreatesProfileAndDoesNotCountAsAliasChange() {
        var profiles = mock(ParticipantProfileRepository.class);
        var settings = mock(ProfileSettingRepository.class);
        var boundaries = mock(ContentBoundaryRepository.class);
        var avatars = mock(AvatarRepository.class);
        var history = mock(AliasHistoryRepository.class);
        UUID owner = UUID.randomUUID();
        UUID avatar = UUID.randomUUID();
        var stored = new AtomicReference<ParticipantProfile>();
        when(profiles.findByAccountId(owner)).thenAnswer(i -> Optional.ofNullable(stored.get()));
        when(profiles.create(any())).thenAnswer(i -> { stored.set(i.getArgument(0)); return stored.get(); });
        when(avatars.canSelect(avatar, owner)).thenReturn(true);
        var service = new UpdateProfileUseCase(profiles, settings, boundaries, avatars, history,
                mock(AliasCryptoPort.class), mock(ProfileAuditPort.class), mock(ProfileIdempotencyPort.class),
                new GetOwnProfileUseCase(profiles, settings, boundaries), Clock.systemUTC());
        var actor = new ActorContext(UUID.randomUUID(), Optional.of(owner), "127.0.0.1");
        var result = service.update(new PatchProfileCommand("FreshAlias", avatar, null, null, null, null, null, null, null, "first-profile-test-key"), actor);
        assertEquals("FreshAlias", result.profile().alias());
        assertEquals(avatar, result.profile().avatarId());
        assertTrue(result.version() >= 1);
        verify(profiles).create(any());
        verify(profiles, never()).update(any());
        verifyNoInteractions(history);
    }

    @Test
    void missingProfileStillRejectsAvatarOwnedByAnotherAccount() {
        var profiles = mock(ParticipantProfileRepository.class);
        var avatars = mock(AvatarRepository.class);
        var service = new UpdateProfileUseCase(profiles, mock(ProfileSettingRepository.class), mock(ContentBoundaryRepository.class), avatars,
                mock(AliasHistoryRepository.class), mock(AliasCryptoPort.class), mock(ProfileAuditPort.class), mock(ProfileIdempotencyPort.class),
                mock(GetOwnProfileUseCase.class), Clock.systemUTC());
        var actor = new ActorContext(UUID.randomUUID(), Optional.of(UUID.randomUUID()), "127.0.0.1");
        assertThrows(ObjectForbiddenException.class, () -> service.update(new PatchProfileCommand("FreshAlias", UUID.randomUUID(), null, null, null, null, null, null, null, "foreign-avatar-test-key"), actor));
        verify(profiles, never()).create(any());
    }
}
