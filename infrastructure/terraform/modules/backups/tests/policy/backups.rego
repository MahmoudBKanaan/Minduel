package minduel.terraform.backups
import rego.v1
deny contains "backup vault public access forbidden" if {
  r := input.resource_changes[_]
  r.type == "google_storage_bucket"
  r.change.after.public_access_prevention != "enforced"
}
deny contains "backup vault retention lock required" if {
  r := input.resource_changes[_]
  r.type == "google_storage_bucket"
  not r.change.after.retention_policy[0].is_locked
}
deny contains "restore default network forbidden" if {
  r := input.resource_changes[_]
  r.type == "google_project"
  r.change.after.auto_create_network
}
deny contains "backup location is not legally approved" if {
  r := input.resource_changes[_]
  r.type == "google_storage_bucket"
  r.change.after.location != "me-central2"
}
deny contains "database backup retention must be finite and 35 days" if {
  r := input.resource_changes[_]
  r.type == "google_compute_resource_policy"
  r.change.after.snapshot_schedule_policy[0].retention_policy[0].max_retention_days != 35
}
deny contains "backup bucket requires customer-managed encryption" if {
  r := input.resource_changes[_]
  r.type == "google_storage_bucket"
  not r.change.after.encryption[0].default_kms_key_name
}
