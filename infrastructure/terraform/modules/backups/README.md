# Backup and isolated restore module

Creates a regional daily persistent-disk snapshot policy, attaches nominated disks, enforces the PostgreSQL
PITR prerequisite, and provisions a separate networkless restore project with an immutable CMEK backup vault.
Writers can only create objects; restore operators receive read access and restore-specific compute storage
permissions. Production readiness requires quarterly database restores, application-consistency verification,
cross-fault-domain exercises and evidence that deleted-user data expires according to approved retention.

Database snapshots and vault objects use finite 35-day rolling retention. Separate encrypted policy
buckets cover object storage, configuration, Terraform state, secrets metadata and audit artefacts;
audit evidence retains five years and other backup copies retain 35 days. All locations must appear
in `approved_backup_locations`; the default permits only Dammam `me-central2`, so replication is
disabled unless Legal/Privacy adds another location. `kms_key_name` must differ from the primary data
key. The group in `backup_key_rotation_owner` owns scheduled rotation, emergency revocation and
quarterly access review; restore operators remain separately enumerated.
