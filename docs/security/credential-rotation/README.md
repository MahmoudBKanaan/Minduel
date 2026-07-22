# Credential rotation runbooks

Status: controlled operational draft. Production execution requires the named service owner,
Security approver, change/incident reference, step-up authentication and immutable audit evidence.
Never place a secret value in a ticket, command history, log, screenshot or this repository.

## Common procedure

1. Confirm scope, owner, dependency map, maintenance impact, rollback condition and evidence path.
2. Create the replacement in the approved secret manager/KMS; do not overwrite the active value.
3. Grant least-privilege access, deploy consumers able to accept old and new credentials, and canary.
4. Activate the replacement, verify authentication/error/latency/audit metrics, then revoke the old value.
5. Search for unexpected use of the old identifier, remove its access, record timestamps and approvals,
   and attach redacted evidence. Any suspected disclosure uses the emergency path immediately.

Rollback means restoring the previous *still-valid* version during the overlap window. Once compromise
is suspected or the old credential is revoked, rollback creates another new credential instead.

## JWT signing keys

- Owner: Identity; approvers: Security and Operations. Routine interval: 90 days or shorter policy.
- Generate a new asymmetric key in KMS/HSM, publish its public JWK under a unique `kid`, and wait at
  least the maximum verifier-cache TTL. Start signing new tokens with it while retaining the prior
  public key for the maximum access-token lifetime plus clock skew.
- Verify issuance, JWKS cache refresh, signature acceptance and unknown-`kid` rejection. Remove the old
  public JWK only after all old tokens expire; disable and schedule destruction of the private key.
- Emergency: stop issuance if integrity is uncertain, create a new key, revoke affected sessions/token
  families, publish the new JWK, and investigate every use of the compromised `kid`.

## KMS data-encryption keys

- Owner: Security Platform; approvers: Privacy and Security. Routine interval: annual cryptoperiod or
  provider/policy maximum; rotate immediately on suspected misuse.
- Create a new enabled key version, change the current encryption version, and keep old versions
  decrypt-only. Canary encrypt/decrypt with required context, then re-encrypt records in bounded,
  resumable batches with counts and integrity checks.
- Disable an old version only after inventory proves no live ciphertext references it and backup/legal
  retention requirements are satisfied. Destruction requires separate approval and restore evidence.

## PostgreSQL credentials

- Owner: Database Operations; approvers: Security and Application Operations. Routine interval: 90 days.
- Create a new login/managed credential with the same audited least privileges and connection limits.
  Update the secret reference, roll instances, drain old pools, and verify migrations, reads and writes.
- Revoke old sessions, disable then drop the old login after the observation window. Emergency rotation
  also reviews database audit logs, network policy and role grants and invalidates leaked connection URLs.

## Redis credentials

- Owner: Platform Operations; approvers: Security. Routine interval: 90 days.
- Create a new ACL user/password with only required key-prefix and command permissions. Deploy clients,
  verify queue/lease/rate-limit behavior and fail-closed degradation, then delete the old ACL user.
- Emergency: pause affected queue admission if coordination integrity is uncertain; never promote Redis
  to a durable source of truth during recovery.

## LiveKit API credentials

- Owner: Media Operations; approvers: Security and Trust & Safety. Routine interval: 90 days.
- Add a new API key/secret, deploy grant issuers, and verify short-lived room grants, participant binding,
  region, permissions and recording-disabled policy. Revoke the old key after outstanding grants expire.
- Emergency: disable new room creation with the media kill switch, rotate, terminate suspect rooms and
  review grant audit identifiers without retaining call content.

## TURN credentials

- Owner: Media Operations; approvers: Security. Routine interval: 90 days; shared static secrets should
  only derive short-lived credentials.
- Add a new derivation secret to TURN and issuers with an overlap window, canary relay allocation in each
  region/network class, switch issuance, wait for credential TTL, then remove the old secret.
- Emergency: restrict relay admission/rates, rotate both sides, expire allocations where supported and
  verify that unauthenticated relay and cross-tenant use remain denied.

## FCM service credentials

- Owner: Notification Operations; approvers: Security. Prefer workload identity; if a service-account
  key is exceptionally approved, routine interval is 90 days maximum.
- Create/authorize the new identity or key with send-only scope, update the secret reference, canary a
  synthetic notification with no sensitive content, then disable and delete the old key.
- Emergency: disable notification sending if abuse is active, revoke the credential, rotate, inspect
  provider audit logs and token-send rates, and do not include participant private data in investigation.

## Administration OIDC credentials

- Owner: Administration Platform; approvers: Security and Privacy Operations. Routine interval: 90 days.
- Register a new client secret/certificate with exact redirect URIs and audience, deploy dual-secret
  validation where supported, and test login, role claims, step-up, logout and session revocation using
  synthetic administrators. Switch active credential and revoke the old one after maximum login flow TTL.
- Emergency: disable administrator login or privileged writes as appropriate, revoke active admin
  sessions, rotate, review privileged audit records and require reauthentication.

## Required evidence

Record credential type and non-secret version/key identifier, environment, reason, change/incident ID,
owners/approvers, creation/activation/revocation timestamps, affected deployments, canary result,
old-credential-use check, rollback decision, exceptions and evidence-manifest digest. Routine rotations
are rehearsed at least annually; emergency rotations are exercised in incident simulations.
