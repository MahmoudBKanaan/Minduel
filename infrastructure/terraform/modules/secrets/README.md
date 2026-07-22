# Minduel Secret Manager module

Creates regional, CMEK-protected Secret Manager entries and additive least-privilege workload access.
Terraform manages metadata and IAM only: it deliberately does not accept or create secret payloads, keeping
secret material out of configuration, plans and state. Versions are populated and rotated through approved
runtime/operations workflows. Secret destruction is delayed and Terraform destroy protection is enabled.
