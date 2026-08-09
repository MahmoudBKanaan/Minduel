# Local-only security relaxations and containment

These controls exist solely to make complete local testing possible. They are not production
defaults and do not satisfy commercial security gates.

| Local-only behavior | Why local needs it | Containment and non-local enforcement |
|---|---|---|
| Generated `.env.local` credentials | External secret managers are unnecessary locally | File is ignored and mode-restricted; Compose requires generated `local-*`/32-byte values; non-local deployment does not consume this file |
| HMAC participant test provider | Avoids Google/passkey dependency | Enabled only by `minduel.authentication.local-provider-enabled`; `LocalOnlySecurityGuard` rejects it outside the single `local` profile |
| HMAC administrator provider and deterministic role identities | Enables RBAC/step-up testing | Same runtime guard; assertion helper requires explicit confirmation; SPA never persists assertions |
| Synthetic participants, content, moderation and privacy fixtures | Repeatable E2E state | Seed is outside Flyway production migrations and only invoked by `local_stack.py`; no real personal data is allowed |
| Mailpit SMTP and local notification recipient | Tests magic links/notifications without external delivery | Mail service is local Compose-only; local marker is rejected by the backend guard outside local |
| Disposable private CA and `.minduel.local` DNS | Enables HTTPS/WSS on emulators/LAN | CA/key are ignored and marked local-only; backend guard rejects local hostnames in non-local profiles; certificate is never a public trust anchor |
| Plain internal Docker DB, Redis, SMTP and LiveKit control links | Traffic stays on private Compose networks | PostgreSQL/Redis are not host-exposed; non-local configuration requires TLS and the runtime guard rejects explicit TLS disablement |
| Static local TURN username/password | Deterministic ICE/TURN testing | Values live only in ignored environment; no Cloud TURN; local hostname/credential markers cannot pass non-local guard |
| Android emulator cleartext `debug` variant | Fast emulator-only diagnostics | `debug` source set only; release has `ALLOW_LOCAL_CLEARTEXT=false`, network logging false, local provider false, and main manifest `usesCleartextTraffic=false` |
| Debuggable `localReview`/`localLanReview`, debug signing, no minification, user-CA trust | Device inspection and local CA use | Separate application IDs/suffixes and source sets; release remains non-debuggable, minified policy-controlled, rejects user CA, and disables local provider/logging |
| Local network logging and verbose container logs | Diagnosis | Redaction-safe `local-logs` removes exact secrets, bearer tokens and JWTs; assessment answers, vectors, E2EE keys and audio remain prohibited |
| Local Grafana administrator credential | Dashboard access without external SSO | Ignored generated password, HTTPS reverse-proxy boundary, loopback/LAN-local DNS; status prints only its location |
| Local notification adapter and deterministic credential fakes | Removes FCM/identity-provider dependencies | Adapter/provider selection is local profile configuration; non-local build verifier rejects local markers |
| Emulator/LAN host port publication | Allows real devices to reach LiveKit/TURN/API | PostgreSQL/Redis stay private; LAN profile requires a private non-loopback IP; firewall exposure is documented as trusted-LAN only |

Enforcement is defense in depth:

1. `LocalOnlySecurityGuard` fails backend startup for mixed `local`/non-local profiles, local provider
   flags, insecure schemes, explicit TLS disablement, synthetic values, or `.minduel.local` markers.
2. `verify_local_security_boundary.py` runs before `local-build` and statically verifies backend
   non-local profiles, Android release flags/manifests, and Compose profile isolation.
3. Backend production validation separately requires TLS, non-local hosts, secrets, KMS, bounded
   sessions, and recording disabled.
4. Android source-set and manifest contract tests prove local CA/debug behavior cannot merge into
   release.
