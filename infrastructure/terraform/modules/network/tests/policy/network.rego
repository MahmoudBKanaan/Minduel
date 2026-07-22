package minduel.terraform.network

import rego.v1

deny contains message if {
  resource := input.resource_changes[_]
  resource.type == "google_compute_network"
  resource.change.after.auto_create_subnetworks != false
  message := "custom-mode VPC is mandatory"
}

deny contains message if {
  resource := input.resource_changes[_]
  resource.type == "google_compute_subnetwork"
  resource.change.after.purpose == "PRIVATE"
  resource.change.after.private_ip_google_access != true
  message := sprintf("private Google access missing on %s", [resource.address])
}

deny contains message if {
  resource := input.resource_changes[_]
  resource.type == "google_compute_firewall"
  resource.change.after.direction == "INGRESS"
  resource.change.after.source_ranges[_] == "0.0.0.0/0"
  count(resource.change.after.allow) > 0
  message := sprintf("world-open ingress forbidden on %s", [resource.address])
}

deny contains message if {
  resource := input.resource_changes[_]
  resource.type == "google_compute_router_nat"
  resource.change.after.log_config[0].enable != true
  message := "Cloud NAT logging is mandatory"
}
