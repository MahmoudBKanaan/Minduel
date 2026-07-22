package minduel.terraform.admin

import rego.v1

deny contains message if {
  resource := input.resource_changes[_]
  resource.type == "google_compute_instance_template"
  count(resource.change.after.network_interface[0].access_config) > 0
  message := "administration origin must remain private"
}
deny contains message if {
  resource := input.resource_changes[_]
  resource.type == "google_compute_firewall"
  "minduel-admin-origin" in resource.change.after.target_tags
  resource.change.after.source_ranges[_] == "0.0.0.0/0"
  message := "administration origin cannot accept world ingress"
}
deny contains message if {
  resource := input.resource_changes[_]
  resource.type == "google_compute_instance_template"
  not "minduel-admin-origin" in resource.change.after.tags
  message := "administration instances require a distinct access-boundary tag"
}
