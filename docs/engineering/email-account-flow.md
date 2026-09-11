# Email account screen

The account screen follows `Screens/Minduel UI-05.png`, using the supplied artwork and Minduel font. It supports name, email verification code, password, sex and age-band selection. Name and demographics are private account data; the public alias is chosen separately during profile setup. Neither demographic field affects matching weights.

Google and Meta currently open the same dismissible Minduel dialog: **Feature will be available soon.** They do not invoke the development provider adapter or authenticate a user.

The email account extension is documented in `contracts/openapi/minduel-email-account.yaml`. Its endpoints are `/v1/auth/email-code`, `/v1/auth/register`, `/v1/auth/password/login` and `/v1/auth/password/reset`. Existing magic-link deep links remain supported.

Codes expire after ten minutes, have a sixty-second resend cooldown and allow at most five incorrect attempts. The server binds codes to email, purpose and challenge ID, serializes concurrent submissions, hashes codes, and consumes them once. New and reset passwords require at least eight characters, including one uppercase and one lowercase English letter. Passwords use BCrypt with cost 12; input is rejected above its 72-byte UTF-8 limit instead of being silently truncated. Resetting a password revokes existing access/refresh sessions. Private name and email are encrypted, included in subject exports, and removed with credentials during account deletion.

Migration V168 adds the credential and challenge tables. The Android client uses an account-scoped installation identifier for email authentication and retains that binding for token refresh. Public authentication failures never trigger token refresh or replay a code submission. Successful registration records the selected policies and proceeds to public profile setup.

## Local email delivery

The development stack uses Mailpit, available on the development computer at <http://127.0.0.1:8025>. Messages are captured there and retained in the `mail-capture-data` volume; they are **not delivered to an external Gmail or other mailbox**. Production delivery requires the existing mail configuration to point to a real SMTP provider. Do not put SMTP secrets in source control.

The local backend now returns an optional `localDevelopmentCode` after SMTP delivery succeeds. Only the exclusive `local` profile with `minduel.authentication.local-provider-enabled=true` creates the expiring in-memory capture. Production responses omit this property. The debug app fills the code only when local identity support is enabled, and only if the response still matches the current email and account flow. This is a development convenience, not proof of mailbox ownership in production. A retry during cooldown preserves the challenge and its code; expired captures are unavailable. Release builds continue to require the emailed code.

## Verification

`AccountValidationTest` covers required fields, email changes, leading-zero codes, password byte limits, login and recovery. `EmailAuthenticationRetryTest` checks that authentication failures cannot refresh or replay submissions. `EmailAccountServiceTest` covers code rejection, expiry, attempt limits, reuse, hashing, cooldowns and password-reset revocation. `AesGcmIdentityCryptoTest` checks private-data export round trips and tamper rejection.

`EmailAccountHttpTest` verifies safe 400/401/429 responses. `LocalMagicLinkControllerProxyTest` prevents the validation-proxy startup regression in the existing local magic-link controller.

`EmailCodeAutofillTest` covers leading zeros, release-build gating, stale email/mode responses, and cooldown preservation. `LocalEmailCodeCaptureTest` verifies profile/property isolation and expiry. The service and HTTP tests also check that local previews match successful delivery, failed delivery produces no preview, and production JSON omits the code entirely.

The debug app should be launched with Android Studio's `productionStandardLayoutDebug` configuration. Automatic Live Edit then supports compatible Compose body changes, including external source edits detected by Studio. Structural changes still require a fresh Run.
