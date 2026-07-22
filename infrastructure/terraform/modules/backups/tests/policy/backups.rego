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
