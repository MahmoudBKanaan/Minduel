package minduel.terraform.redis

import rego.v1

deny contains "Redis node has a public access configuration" if {
  resource := input.resource_changes[_]
  resource.type == "google_compute_instance"
  count(resource.change.after.network_interface[0].access_config) > 0
}

deny contains "Redis node deletion protection is disabled" if {
  resource := input.resource_changes[_]
  resource.type == "google_compute_instance"
  not resource.change.after.deletion_protection
}

deny contains "Redis data disk lacks CMEK" if {
  resource := input.resource_changes[_]
  resource.type == "google_compute_disk"
  not resource.change.after.disk_encryption_key[0].kms_key_self_link
}

deny contains "Redis startup is not TLS-only" if {
  resource := input.resource_changes[_]
  resource.type == "google_compute_instance"
  not contains(resource.change.after.metadata_startup_script, "tls-port 6379")
}

deny contains "Redis memory is not bounded" if {
  resource := input.resource_changes[_]
  resource.type == "google_compute_instance"
  not contains(resource.change.after.metadata_startup_script, "maxmemory-policy noeviction")
}
