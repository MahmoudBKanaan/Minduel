# Minduel PostgreSQL 18 module

Creates a private Cloud SQL for PostgreSQL 18 regional HA instance. Public IPv4 is disabled; access uses
the network module's Private Service Access path. The instance uses Enterprise Plus, SSD, CMEK, deletion
protection, encrypted connections, automatic storage growth, 35 retained backups and seven days of
transaction logs for PITR. IAM database authentication and SCRAM password encryption are enabled.
The rolling backup count is fixed at 35 so automated snapshots cannot silently become indefinite.
Cloud SQL continuous transaction-log archiving is enabled through PITR; the module rejects a
declared recovery-point interval above 15 minutes. The database CMEK and the separate backup-vault
CMEK are deliberately different keys.

Query Insights is disabled to avoid collecting SQL text that might contain private values. Cloud
Monitoring policies cover sustained CPU, memory and disk saturation without query capture. Operational
release evidence must include restore, failover, RPO/RTO and capacity exercises; Terraform configuration
alone does not prove those controls.

Cloud SQL currently maps `POSTGRES_18` to its controlled PostgreSQL 18 maintenance release. Minor patch
rollout remains provider-managed and must be tracked through the dependency/compatibility process.
