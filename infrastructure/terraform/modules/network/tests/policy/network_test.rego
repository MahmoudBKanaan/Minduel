package minduel.terraform.network

import rego.v1

test_secure_plan_has_no_denials if {
  result := deny with input as {"resource_changes": [
    {"address": "google_compute_network.this", "type": "google_compute_network", "change": {"after": {"auto_create_subnetworks": false}}},
    {"address": "google_compute_subnetwork.app", "type": "google_compute_subnetwork", "change": {"after": {"purpose": "PRIVATE", "private_ip_google_access": true}}},
    {"address": "google_compute_router_nat.this", "type": "google_compute_router_nat", "change": {"after": {"log_config": [{"enable": true}]}}}
  ]}
  count(result) == 0
}

test_world_open_ingress_is_denied if {
  result := deny with input as {"resource_changes": [{
    "address": "google_compute_firewall.bad", "type": "google_compute_firewall",
    "change": {"after": {"direction": "INGRESS", "source_ranges": ["0.0.0.0/0"], "allow": [{"protocol": "tcp"}]}}
  }]}
  count(result) == 1
}
