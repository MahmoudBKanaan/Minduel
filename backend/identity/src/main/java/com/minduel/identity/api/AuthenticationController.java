package com.minduel.identity.api;

import com.minduel.identity.api.model.LogoutRequest;
import com.minduel.identity.api.model.LogoutResponse;
import com.minduel.identity.api.model.MagicLinkRedeemRequest;
import com.minduel.identity.api.model.MagicLinkRedeemResponse;
import com.minduel.identity.api.model.MagicLinkRequestRequest;
import com.minduel.identity.api.model.MagicLinkRequestResponse;
import com.minduel.identity.api.model.ProviderLoginRequest;
import com.minduel.identity.api.model.ProviderLoginResponse;
import com.minduel.identity.api.model.RefreshSessionRequest;
import com.minduel.identity.api.model.RefreshSessionResponse;
import com.minduel.identity.application.ActorContext;
import com.minduel.identity.application.ActorContextResolver;
import com.minduel.identity.application.AuthenticateProviderUseCase;
import com.minduel.identity.application.LogoutCommand;
import com.minduel.identity.application.LogoutResult;
import com.minduel.identity.application.LogoutUseCase;
import com.minduel.identity.application.MagicLinkRedeemCommand;
import com.minduel.identity.application.MagicLinkRedeemResult;
import com.minduel.identity.application.MagicLinkRequestCommand;
import com.minduel.identity.application.MagicLinkRequestResult;
import com.minduel.identity.application.ProviderLoginCommand;
import com.minduel.identity.application.ProviderLoginResult;
import com.minduel.identity.application.RedeemMagicLinkUseCase;
import com.minduel.identity.application.RefreshSessionCommand;
import com.minduel.identity.application.RefreshSessionResult;
import com.minduel.identity.application.RefreshSessionUseCase;
import com.minduel.identity.application.RequestMagicLinkUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Optional;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/auth")
@Validated
public final class AuthenticationController {
    private final AuthenticateProviderUseCase authenticateProvider;
    private final RequestMagicLinkUseCase requestMagicLink;
    private final RedeemMagicLinkUseCase redeemMagicLink;
    private final RefreshSessionUseCase refreshSession;
    private final LogoutUseCase logout;
    private final ActorContextResolver actorContexts;

    public AuthenticationController(
            AuthenticateProviderUseCase authenticateProvider,
            RequestMagicLinkUseCase requestMagicLink,
            RedeemMagicLinkUseCase redeemMagicLink,
            RefreshSessionUseCase refreshSession,
            LogoutUseCase logout,
            ActorContextResolver actorContexts) {
        this.authenticateProvider = authenticateProvider;
        this.requestMagicLink = requestMagicLink;
        this.redeemMagicLink = redeemMagicLink;
        this.refreshSession = refreshSession;
        this.logout = logout;
        this.actorContexts = actorContexts;
    }

    @PostMapping("/provider")
    public ResponseEntity<ProviderLoginResponse> providerLogin(
            @Valid @RequestBody ProviderLoginRequest request,
            @RequestHeader("Idempotency-Key") @Size(min = 16, max = 128) @Pattern(regexp = "^[A-Za-z0-9._~-]+$") String idempotencyKey,
            @RequestHeader(value = "X-Correlation-Id", required = false) String clientCorrelationId) {
        ActorContext actor = actorContexts.resolve(Optional.ofNullable(clientCorrelationId));
        ProviderLoginCommand command = new ProviderLoginCommand(
                ProviderLoginCommand.Provider.valueOf(request.provider().name()),
                request.assertion(),
                request.nonce(),
                request.deviceId(),
                request.deviceName(),
                ProviderLoginCommand.Language.valueOf(request.language().name()),
                idempotencyKey);
        ProviderLoginResult result = authenticateProvider.authenticate(command, actor);
        ProviderLoginResponse response = new ProviderLoginResponse(
                result.accountId(),
                result.accessToken(),
                result.accessTokenExpiresAt(),
                result.refreshToken(),
                result.sessionId(),
                ProviderLoginResponse.OnboardingState.valueOf(
                        result.onboardingState().name()),
                result.requiredPolicyVersions());
        return ResponseEntity.ok()
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(response);
    }

    @PostMapping("/magic-link")
    public ResponseEntity<MagicLinkRequestResponse> requestMagicLink(
            @Valid @RequestBody MagicLinkRequestRequest request,
            @RequestHeader("Idempotency-Key") @Size(min = 16, max = 128) @Pattern(regexp = "^[A-Za-z0-9._~-]+$") String idempotencyKey,
            @RequestHeader(value = "X-Correlation-Id", required = false) String clientCorrelationId) {
        ActorContext actor = actorContexts.resolve(Optional.ofNullable(clientCorrelationId));
        MagicLinkRequestCommand command = new MagicLinkRequestCommand(
                request.email(),
                MagicLinkRequestCommand.Language.valueOf(request.language().name()),
                request.redirectNonce(),
                idempotencyKey);
        MagicLinkRequestResult result = this.requestMagicLink.request(command, actor);
        return ResponseEntity.accepted()
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(new MagicLinkRequestResponse(result.accepted(), result.cooldownSeconds()));
    }

    @PostMapping("/magic-link/redeem")
    public ResponseEntity<MagicLinkRedeemResponse> redeemMagicLink(
            @Valid @RequestBody MagicLinkRedeemRequest request,
            @RequestHeader("Idempotency-Key") @Size(min = 16, max = 128) @Pattern(regexp = "^[A-Za-z0-9._~-]+$") String idempotencyKey,
            @RequestHeader(value = "X-Correlation-Id", required = false) String clientCorrelationId) {
        ActorContext actor = actorContexts.resolve(Optional.ofNullable(clientCorrelationId));
        MagicLinkRedeemCommand command =
                new MagicLinkRedeemCommand(request.token(), request.deviceId(), request.deviceName(), idempotencyKey);
        MagicLinkRedeemResult result = this.redeemMagicLink.redeem(command, actor);
        MagicLinkRedeemResponse response = new MagicLinkRedeemResponse(
                result.accountId(),
                result.accessToken(),
                result.accessTokenExpiresAt(),
                result.refreshToken(),
                result.sessionId(),
                MagicLinkRedeemResponse.OnboardingState.valueOf(
                        result.onboardingState().name()));
        return ResponseEntity.ok()
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(response);
    }

    @PostMapping("/refresh")
    public ResponseEntity<RefreshSessionResponse> refreshSession(
            @Valid @RequestBody RefreshSessionRequest request,
            @RequestHeader("Idempotency-Key") @Size(min = 16, max = 128) @Pattern(regexp = "^[A-Za-z0-9._~-]+$") String idempotencyKey,
            @RequestHeader(value = "X-Correlation-Id", required = false) String clientCorrelationId) {
        ActorContext actor = actorContexts.resolve(Optional.ofNullable(clientCorrelationId));
        RefreshSessionResult result = refreshSession.refresh(
                new RefreshSessionCommand(request.refreshToken(), request.deviceId(), idempotencyKey), actor);
        return ResponseEntity.ok()
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(new RefreshSessionResponse(
                        result.accessToken(), result.accessTokenExpiresAt(),
                        result.refreshToken(), result.sessionId()));
    }

    @PostMapping("/logout")
    public ResponseEntity<LogoutResponse> logout(
            @Valid @RequestBody LogoutRequest request,
            @RequestHeader("Idempotency-Key") @Size(min = 16, max = 128) @Pattern(regexp = "^[A-Za-z0-9._~-]+$") String idempotencyKey,
            @RequestHeader(value = "X-Correlation-Id", required = false) String clientCorrelationId) {
        ActorContext actor = actorContexts.resolve(Optional.ofNullable(clientCorrelationId));
        LogoutResult result = logout.logout(new LogoutCommand(request.sessionId(), idempotencyKey), actor);
        return ResponseEntity.ok()
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(new LogoutResponse(result.loggedOut()));
    }
}
