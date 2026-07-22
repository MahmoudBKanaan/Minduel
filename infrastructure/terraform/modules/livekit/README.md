# Regional LiveKit media module

Deploys digest-pinned LiveKit 1.12 nodes in a regional autoscaled MIG with separate TCP and UDP external
passthrough load paths. Runtime credentials come from Secret Manager and LiveKit depends on private,
authenticated TLS Redis. Configuration is audio-only, limits rooms to two participants and deliberately
contains no recording, egress, ingress, SIP or composition service. Commercial readiness still requires
measured media capacity, E2EE validation, failover exercises and approved DNS/TLS integration.
