# Keyless GitHub Actions identity

Creates a Google Cloud Workload Identity Pool, GitHub OIDC provider and dedicated CI service account.
Federation is restricted using the immutable GitHub repository ID, immutable owner ID, exact repository name
and an explicit set of protected refs. The repository principal receives only Workload Identity User and the
service account receives only explicitly supplied project roles. No service-account keys are created.

GitHub workflows should request `id-token: write`, use the provider and service-account outputs, and retain
minimal job permissions. Environment approvals and protected branches remain mandatory deployment controls.
