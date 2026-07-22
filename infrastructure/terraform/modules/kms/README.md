# Minduel KMS module

Creates separate regional key rings and protected keys for application data, backups, logs and signing.
Encryption keys rotate automatically; signing uses an asymmetric P-256 key and is rotated through the
controlled signing-key runbook. All keys use delayed destruction and Terraform destroy prevention.
Optional IAM bindings are additive and restrict callers to encryption/decryption, signing or public-key
viewing roles. Production access, rotation rehearsals and break-glass controls remain release evidence.
