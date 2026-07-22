# Minduel Redis 8.8 HA fallback module

Implements the approved self-managed fallback for the exact Redis 8.8 baseline using three private,
deletion-protected nodes across distinct zones. Images are digest pinned; disks use CMEK; authentication,
mutual TLS material and private keys are fetched from Secret Manager at boot and never enter Terraform
state. Redis is bounded by `maxmemory`, uses `noeviction`, AOF every-second persistence and exposes only
TLS port 6379 to approved client CIDRs. Cluster traffic is isolated and logged.

Each node runs a TLS-only Sentinel process with quorum two and controlled failover timers. The nodes,
replica seed and Sentinel configuration are infrastructure foundations, not evidence of failover readiness.
Production approval requires failover, split-brain, restore, rotation, memory-pressure and telemetry tests.
