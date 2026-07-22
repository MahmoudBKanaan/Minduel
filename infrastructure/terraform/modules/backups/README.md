# Backup and isolated restore module

Creates a regional daily persistent-disk snapshot policy, attaches nominated disks, enforces the PostgreSQL
PITR prerequisite, and provisions a separate networkless restore project with an immutable CMEK backup vault.
Writers can only create objects; restore operators receive read access and restore-specific compute storage
permissions. Production readiness requires quarterly database restores, application-consistency verification,
cross-fault-domain exercises and evidence that deleted-user data expires according to approved retention.
