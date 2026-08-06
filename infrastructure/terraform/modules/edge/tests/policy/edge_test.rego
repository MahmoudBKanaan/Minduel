package minduel.terraform.edge

import rego.v1

test_secure_edge_has_no_denials if {
  result := deny with input as {"resource_changes": [
    {"type": "google_compute_forwarding_rule", "change": {"after": {"port_range": "443"}}},
    {"type": "google_compute_region_backend_service", "change": {"after": {"security_policy": "policy-id"}}},
    {"type": "google_certificate_manager_certificate", "change": {"after": {"managed": [{}]}}},
    {"type": "google_compute_region_ssl_policy", "change": {"after": {"min_tls_version": "TLS_1_2"}}},
    {"type": "google_compute_region_security_policy_rule", "change": {"after": {"priority": 1110, "action": "rate_based_ban"}}}
  ]}
  count(result) == 0}
