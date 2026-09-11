package com.minduel.application.api;

import com.minduel.config.LocalMagicLinkCapture;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Local-only one-time retrieval of a magic link already accepted by the SMTP capture service. */
@RestController
@RequestMapping("/v1/auth/local/magic-link-token")
@Validated
@ConditionalOnProperty(prefix = "minduel.authentication", name = "local-provider-enabled", havingValue = "true")
public class LocalMagicLinkController {
    private final LocalMagicLinkCapture capture;

    public LocalMagicLinkController(LocalMagicLinkCapture capture) {
        this.capture = capture;
    }

    @GetMapping
    public ResponseEntity<LocalMagicLinkTokenResponse> take(
            @RequestParam @NotBlank @Email @Size(max = 254) String email,
            @RequestParam @NotBlank @Size(min = 16, max = 256) String redirectNonce) {
        return capture.take(email, redirectNonce)
                .map(token -> ResponseEntity.ok(new LocalMagicLinkTokenResponse(token)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    public record LocalMagicLinkTokenResponse(String token) {}
}
