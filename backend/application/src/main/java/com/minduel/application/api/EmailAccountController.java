package com.minduel.application.api;

import com.minduel.application.application.EmailAccountService;
import com.minduel.identity.application.ActorContextResolver;
import com.minduel.identity.application.MagicLinkRedeemResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/auth")
public class EmailAccountController {
    private final EmailAccountService accounts;
    private final ActorContextResolver actors;

    public EmailAccountController(EmailAccountService accounts, ActorContextResolver actors) {
        this.accounts = accounts;
        this.actors = actors;
    }

    // Handle rejected values without logging request bodies or passwords.
    @org.springframework.web.bind.annotation.ExceptionHandler({
        org.springframework.web.bind.MethodArgumentNotValidException.class,
        org.springframework.http.converter.HttpMessageNotReadableException.class
    })
    public ResponseEntity<org.springframework.http.ProblemDetail> invalidRequest() {
        return ResponseEntity.badRequest()
                .body(org.springframework.http.ProblemDetail.forStatusAndDetail(
                        org.springframework.http.HttpStatus.BAD_REQUEST, "Check the account details"));
    }

    @org.springframework.web.bind.annotation.ExceptionHandler(
            org.springframework.web.server.ResponseStatusException.class)
    public ResponseEntity<org.springframework.http.ProblemDetail> accountError(
            org.springframework.web.server.ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode())
                .body(org.springframework.http.ProblemDetail.forStatusAndDetail(
                        error.getStatusCode(),
                        error.getReason() == null ? "Unable to complete authentication" : error.getReason()));
    }

    @PostMapping("/email-code")
    public ResponseEntity<EmailAccountService.CodeSent> code(@Valid @RequestBody CodeRequest input) {
        return ResponseEntity.accepted()
                .body(accounts.sendCode(
                        input.email(), input.purpose(), input.language(), actors.resolve(Optional.empty())));
    }

    @PostMapping("/register")
    public MagicLinkRedeemResult register(@Valid @RequestBody RegisterRequest input) {
        return accounts.register(
                new EmailAccountService.Registration(
                        input.email(),
                        input.challengeId(),
                        input.code(),
                        input.password(),
                        input.name(),
                        input.sex(),
                        input.ageBand(),
                        input.deviceId(),
                        input.deviceName()),
                actors.resolve(Optional.empty()));
    }

    @PostMapping("/password/login")
    public MagicLinkRedeemResult login(@Valid @RequestBody LoginRequest input) {
        return accounts.login(
                input.email(),
                input.password(),
                input.deviceId(),
                input.deviceName(),
                actors.resolve(Optional.empty()));
    }

    @PostMapping("/password/reset")
    public MagicLinkRedeemResult reset(@Valid @RequestBody ResetRequest input) {
        return accounts.reset(
                new EmailAccountService.Reset(
                        input.email(),
                        input.challengeId(),
                        input.code(),
                        input.password(),
                        input.deviceId(),
                        input.deviceName()),
                actors.resolve(Optional.empty()));
    }

    public record CodeRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotNull @Pattern(regexp = "REGISTER|RESET") String purpose,
            @NotNull @Pattern(regexp = "en|ar") String language) {}

    public record RegisterRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotNull UUID challengeId,
            @NotNull @Pattern(regexp = "[0-9]{6}") String code,

            @NotNull @Size(min = 8, max = 72) @Pattern(regexp = "(?s)(?=.*[A-Z])(?=.*[a-z]).*")
                    String password,

            @NotBlank @Size(min = 2, max = 60) String name,
            @NotNull @Pattern(regexp = "MALE|FEMALE|OTHER") String sex,

            @NotNull @Pattern(regexp = "AGE_18_29|AGE_30_39|AGE_40_PLUS") String ageBand,

            @NotNull UUID deviceId,
            @NotBlank @Size(max = 100) String deviceName) {
        @Override
        public String toString() {
            return "RegisterRequest[redacted]";
        }
    }

    public record LoginRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotNull @Size(min = 1, max = 72) String password,
            @NotNull UUID deviceId,
            @NotBlank @Size(max = 100) String deviceName) {
        @Override
        public String toString() {
            return "LoginRequest[redacted]";
        }
    }

    public record ResetRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotNull UUID challengeId,
            @NotNull @Pattern(regexp = "[0-9]{6}") String code,

            @NotNull @Size(min = 8, max = 72) @Pattern(regexp = "(?s)(?=.*[A-Z])(?=.*[a-z]).*")
                    String password,

            @NotNull UUID deviceId,
            @NotBlank @Size(max = 100) String deviceName) {
        @Override
        public String toString() {
            return "ResetRequest[redacted]";
        }
    }
}
