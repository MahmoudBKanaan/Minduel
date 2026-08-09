package com.minduel.battle.api;

import com.minduel.battle.infrastructure.livekit.LiveKitWebhookService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Internal callback boundary used only by the self-hosted LiveKit server. */
@RestController
@RequestMapping("/internal/livekit")
public final class LiveKitWebhookController {
    private final LiveKitWebhookService webhooks;

    public LiveKitWebhookController(LiveKitWebhookService webhooks) {
        this.webhooks = webhooks;
    }

    @PostMapping(path = "/webhook", consumes = "application/webhook+json")
    public ResponseEntity<Void> receive(
            @RequestBody String body, @RequestHeader(name = "Authorization", required = false) String authorization) {
        try {
            webhooks.receive(body, authorization);
            return ResponseEntity.noContent().build();
        } catch (LiveKitWebhookService.InvalidWebhookException invalid) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "invalid LiveKit webhook");
        }
    }
}
