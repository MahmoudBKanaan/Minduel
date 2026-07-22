# Ephemeral development smoke environment

CI-only network and one signed, digest-pinned test workload. The smoke port is restricted to the current
runner `/32`; state exists only in the CI workspace. The workflow always destroys the environment.
The workflow runs inside the repository-configured `MINDUEL_CI_IMAGE`, which must itself be digest pinned
and contain the controlled Terraform, gcloud, OPA, cosign, curl, jq and Git toolchain.
