package minduel.terraform.livekit
import rego.v1
deny contains "LiveKit public NIC forbidden" if {
  r := input.resource_changes[_]
  r.type == "google_compute_instance_template"
  count(r.change.after.network_interface[0].access_config) > 0
}
deny contains "LiveKit image must be immutable" if {
  r := input.resource_changes[_]
  r.type == "google_compute_instance_template"
  contains(r.change.after.metadata_startup_script, ":latest")
}
