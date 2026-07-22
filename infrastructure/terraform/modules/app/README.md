# Minduel Spring Boot application module

Verifies the digest-pinned Spring Boot container signature before running it on a private regional managed instance group spanning at
least two zones. Instances have no public IP, use CMEK-encrypted boot disks, Shielded VM controls,
OS Login, blocked project SSH keys and a dedicated least-privilege service account. The MIG performs
autohealing and proactive zero-unavailable replacement. The container runs as UID 65532 with a read-only
root filesystem, bounded PIDs, no privileged capabilities and `no-new-privileges`.

The image and source OS image must be immutable. Terraform accepts only non-secret runtime values;
secret-like keys are rejected because values would enter Terraform state. Workload secrets must be
retrieved at runtime through narrowly scoped resource-level IAM added outside this module.

Autoscaling is absent by default and can be created only with an approved `CAP-nnnn` measured-capacity
evidence reference. The returned regional instance group attaches to the edge module. Network firewall policy must allow
the `minduel-backend` tag only from the proxy-only and health-check ranges.
