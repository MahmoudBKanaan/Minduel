# Phase 8 local media acceptance

Run the reproducible Windows acceptance command from the repository root:

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\verify-phase8-media.ps1
```

The test builds the synthetic client from `phase8-client/Dockerfile`, starts the immutable
LiveKit and Coturn images on an isolated Docker network, and uses the real backend media adapter
to create each room and issue two five-minute, room-scoped grants. Both clients publish mono Opus
with LiveKit GCM frame encryption and must decrypt peer audio into PCM before the test proceeds.

The first scenario proves encrypted audio, backend revocation, grant reauthorization/reconnect,
and authoritative room deletion. The second applies Pion's `ICETransportPolicyRelay` to both
clients; because host, server-reflexive, and peer-reflexive candidate pairs are forbidden, the
same decrypted-audio assertion proves that Coturn relayed the media.

The test uses no LiveKit Cloud endpoint and binds no project host ports, including 8080 or 8081.
The first run can take several minutes while the pinned Go client image compiles; subsequent runs
reuse Docker layers.
