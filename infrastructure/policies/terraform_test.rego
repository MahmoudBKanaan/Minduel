package minduel.infrastructure.terraform

import rego.v1

test_secure_plan if {
  count(deny with input as {"resource_changes": [
    {"address": "google_sql_database_instance.db", "type": "google_sql_database_instance", "change": {"actions": ["create"], "after": {"settings": [{"ip_configuration": [{"ipv4_enabled": false}], "backup_configuration": [{"enabled": true, "point_in_time_recovery_enabled": true}]}]}}},
    {"address": "google_compute_instance_template.app", "type": "google_compute_instance_template", "change": {"actions": ["create"], "after": {"network_interface": [{"access_config": []}], "disk": [{"disk_encryption_key": [{"kms_key_self_link": "kms"}]}], "metadata_startup_script": "image@sha256:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"}}}
  ]}) == 0
}

test_public_database_denied if {
  "google_sql_database_instance.db exposes a public database address" in deny with input as {"resource_changes": [{"address": "google_sql_database_instance.db", "type": "google_sql_database_instance", "change": {"actions": ["create"], "after": {"settings": [{"ip_configuration": [{"ipv4_enabled": true}], "backup_configuration": [{"enabled": true, "point_in_time_recovery_enabled": true}]}]}}}]}
}

test_public_redis_denied if {
  "google_compute_instance.redis exposes a public Redis address" in deny with input as {"resource_changes": [{"address": "google_compute_instance.redis", "type": "google_compute_instance", "change": {"actions": ["create"], "after": {"network_interface": [{"access_config": [{}]}], "boot_disk": [{"kms_key_self_link": "kms"}]}}}]}
}

test_public_admin_denied if {
  "google_compute_firewall.admin permits global admin ingress" in deny with input as {"resource_changes": [{"address": "google_compute_firewall.admin", "type": "google_compute_firewall", "change": {"actions": ["create"], "after": {"source_ranges": ["0.0.0.0/0"]}}}]}
}

test_unencrypted_disk_denied if {
  "google_compute_disk.data creates an unencrypted standalone disk" in deny with input as {"resource_changes": [{"address": "google_compute_disk.data", "type": "google_compute_disk", "change": {"actions": ["create"], "after": {"disk_encryption_key": []}}}]}
}

test_broad_role_denied if {
  "google_project_iam_member.ci grants broad service-account role roles/owner" in deny with input as {"resource_changes": [{"address": "google_project_iam_member.ci", "type": "google_project_iam_member", "change": {"actions": ["create"], "after": {"role": "roles/owner", "member": "serviceAccount:ci@example"}}}]}
}

test_unpinned_image_denied if {
  "google_compute_instance_template.app uses an unpinned workload image" in deny with input as {"resource_changes": [{"address": "google_compute_instance_template.app", "type": "google_compute_instance_template", "change": {"actions": ["create"], "after": {"disk": [{"disk_encryption_key": [{"kms_key_self_link": "kms"}]}], "metadata_startup_script": "image:latest"}}}]}
}

test_missing_backup_denied if {
  "google_sql_database_instance.db is missing enabled backups" in deny with input as {"resource_changes": [{"address": "google_sql_database_instance.db", "type": "google_sql_database_instance", "change": {"actions": ["create"], "after": {"settings": [{"ip_configuration": [{"ipv4_enabled": false}], "backup_configuration": [{"enabled": false, "point_in_time_recovery_enabled": false}]}]}}}]}
}

test_missing_pitr_denied if {
  "google_sql_database_instance.db is missing point-in-time recovery" in deny with input as {"resource_changes": [{"address": "google_sql_database_instance.db", "type": "google_sql_database_instance", "change": {"actions": ["create"], "after": {"settings": [{"ip_configuration": [{"ipv4_enabled": false}], "backup_configuration": [{"enabled": true, "point_in_time_recovery_enabled": false}]}]}}}]}
}
