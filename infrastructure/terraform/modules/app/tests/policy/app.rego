package minduel.terraform.app

import rego.v1

deny contains message if {
  resource := input.resource_changes[_]
  resource.type == "google_compute_instance_template"
  count(resource.change.after.network_interface[0].access_config) > 0
  message := "application instances must not have public addresses"
}
deny contains "application container must run non-root" if {
  resource := input.resource_changes[_]
  resource.type == "google_compute_instance_template"
  not contains(resource.change.after.metadata_startup_script, "--user 65532:65532")
}
deny contains "application root filesystem must be read-only" if {
  resource := input.resource_changes[_]
  resource.type == "google_compute_instance_template"
  not contains(resource.change.after.metadata_startup_script, "--read-only")
}
deny contains "application capabilities must be dropped" if {
  resource := input.resource_changes[_]
  resource.type == "google_compute_instance_template"
  not contains(resource.change.after.metadata_startup_script, "--cap-drop=ALL")
}
deny contains "application signature must be verified" if {
  resource := input.resource_changes[_]
  resource.type == "google_compute_instance_template"
  not contains(resource.change.after.metadata_startup_script, "verify --key")
}
deny contains message if {
  resource := input.resource_changes[_]
  resource.type == "google_compute_instance_template"
  not resource.change.after.shielded_instance_config[0].enable_secure_boot
  message := "Shielded VM Secure Boot is mandatory"
}
deny contains message if {
  resource := input.resource_changes[_]
  resource.type == "google_compute_region_autoscaler"
  resource.change.after.autoscaling_policy[0].min_replicas < 2
  message := "regional application minimum replicas must be at least two"
}
deny contains message if {
  resource := input.resource_changes[_]
  resource.type == "google_compute_instance_template"
  not regex.match("@sha256:[a-f0-9]{64}", resource.change.after.metadata_startup_script)
  message := "container image must be digest pinned"
}
