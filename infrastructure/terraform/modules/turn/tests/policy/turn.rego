package minduel.terraform.turn
import rego.v1
deny contains "TURN anonymous authentication forbidden" if {
  r := input.resource_changes[_]
  r.type == "google_compute_instance_template"
  contains(r.change.after.metadata_startup_script, "no-auth")
}
deny contains "TURN quotas required" if {
  r := input.resource_changes[_]
  r.type == "google_compute_instance_template"
  not contains(r.change.after.metadata_startup_script, "user-quota=")
}
