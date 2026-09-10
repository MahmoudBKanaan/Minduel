# Alias and avatar setup

The September 10 user request extends the knowledge base's curated-only V1 scope: the camera tile selects a user image from device storage. It is an action, not an avatar ID. Android uses `OpenDocument` with `image/*`; cancellation preserves the current selection. The selected image is decoded off the UI thread, oriented by ImageDecoder, resized to at most 512 pixels, center-cropped, and encoded as JPEG without source metadata. Inputs above 10 MB or unreadable images receive localized feedback.

Continue checks alias availability, uploads a pending photo if present, and saves the alias/avatar. It guards duplicate submissions and preserves a successfully uploaded avatar if profile saving fails. The backend independently enforces uniqueness and avatar ownership. Selecting a bundled avatar discards the pending photo. Saved photos render in the profile and friend views through authenticated image requests.

The former failure had two causes: account creation did not create a participant profile, but PATCH required an existing row; and the UI's bundled avatar IDs were absent from the database. `UpdateProfileUseCase.update` now wraps creation/update, settings, audit and idempotency in one transaction, creates the first profile when both required fields are present, and does not count initial alias selection as an alias change. Migration V169 registers the 16 bundled choices and creates owned image storage. Camera tiles are excluded from identity choices.

## Image API

Live verification also exposed a third save blocker: the profile audit adapter wrote directly to `audit_event`, although the runtime role has no access to that restricted table. V170 adds a bounded append function for `profile.patch` and `profile.alias.change` on the actor's own profile. The adapter uses that function in the same transaction; base-table permissions remain restricted.

- `POST /v1/profile/avatars`: authenticated JPEG body, at most 1 MiB and 1024×1024 pixels; returns `{ "avatarId": "uuid" }`. Validated images are decoded and re-encoded server-side. Repeated identical owner uploads reuse the existing ID; new uploads are limited to ten per account per hour.
- `GET /v1/profile/avatars/{id}/image`: authenticated JPEG response, `Cache-Control: no-store`. Only the owner can preview an unselected upload. Selected public avatars are readable by authenticated participants. Other accounts cannot select another owner's upload as their own avatar.
- `PATCH /v1/profile`: existing contract; now supports first-time creation using alias and avatar ID as well as subsequent changes.

Images remain outside the curated catalogue, are included in owner exports, and their bytes are removed during account deletion. Source filenames, storage URIs, EXIF and location metadata are not stored.

## Verification

`FirstProfileCreationTest` covers creating a missing profile and rejecting an unavailable/foreign avatar. Existing profile update and catalogue tests remain relevant. `ProfileAvatarImageServiceTest` checks JPEG round trips and rejects malformed data, excess bytes, unsupported formats and dimensions. `ProfileSetupContractTest` distinguishes the two camera actions from the 16 selectable bundled avatars. Local integration checks exercise first-profile persistence, idempotency, every bundled avatar, duplicate aliases, photo upload/read-back, upload deduplication, ownership and malformed uploads.
