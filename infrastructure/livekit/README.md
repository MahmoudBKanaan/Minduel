# LiveKit runtime image

The wrapper uses the official LiveKit Server 1.12.0 multi-platform digest, copies only the reviewed
audio-only configuration and runs as numeric user `65532:65532`. Supply `LIVEKIT_KEYS` and any private
Redis settings at deployment through the approved secret mechanism. Run with a read-only root
filesystem, all Linux capabilities dropped, `no-new-privileges` and a small `/tmp` tmpfs.

Do not add recording, egress, ingress, SIP or video configuration without an approved ADR and KB
change. `tools/containers/verify-images.sh` builds, scans, emits an SBOM, tests the runtime contract and
signs the immutable digest.
