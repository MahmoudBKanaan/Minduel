# Terraform plan guardrails

Evaluate Terraform plan JSON before apply. The policy denies public Cloud SQL or Redis, global admin ingress,
unencrypted disks, broad service-account roles, unpinned application images, and Cloud SQL without backups/PITR.
The runners execute policy unit tests and optionally evaluate one plan JSON file. They are opt-in and were not
executed while implementing backlog item 1999.
