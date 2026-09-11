package com.minduel.application.api;

import com.minduel.application.application.ProfileAvatarImageService;
import com.minduel.identity.application.ActorContextResolver;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/v1/profile/avatars")
public class ProfileAvatarImageController {
    private final ProfileAvatarImageService images;
    private final ActorContextResolver actors;

    public ProfileAvatarImageController(ProfileAvatarImageService images, ActorContextResolver actors) {
        this.images = images;
        this.actors = actors;
    }

    @PostMapping(consumes = MediaType.IMAGE_JPEG_VALUE)
    public Map<String, UUID> upload(HttpServletRequest request) throws IOException {
        UUID owner = owner();
        byte[] bytes = request.getInputStream().readNBytes(ProfileAvatarImageService.MAX_BYTES + 1);
        return Map.of("avatarId", images.upload(owner, bytes));
    }

    @GetMapping(value = "/{id}/image", produces = MediaType.IMAGE_JPEG_VALUE)
    public ResponseEntity<byte[]> image(@PathVariable UUID id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(MediaType.IMAGE_JPEG).body(images.read(owner(), id));
    }

    private UUID owner() {
        return actors.resolve(Optional.empty()).accountId()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ProblemDetail> invalid(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).body(
                ProblemDetail.forStatusAndDetail(error.getStatusCode(), error.getReason() == null ? "Unable to load avatar" : error.getReason()));
    }
}
