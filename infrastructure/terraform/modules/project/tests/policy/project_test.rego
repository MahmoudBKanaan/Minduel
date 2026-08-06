package minduel.terraform.project

import rego.v1

test_secure_plan_has_no_denials if {
  result := deny with input as {
    "resource_changes": [
      {"type": "google_project", "change": {"after": {"auto_create_network": false}}},
      {"type": "google_project_iam_audit_config", "change": {"after": {"audit_log_config": [{}, {}, {}]}}},
      {"type": "google_billing_budget", "change": {"after": {}}}
    ]
  }
  count(result) == 0
}

test_insecure_default_network_is_denied if {
  result := deny with input as {"resource_changes": [
    {"type": "google_project", "change": {"after": {"auto_create_network": true}}},
    {"type": "google_project_iam_audit_config", "change": {"after": {"audit_log_config": [{}, {}, {}]}}},
    {"type": "google_billing_budget", "change": {"after": {}}}
  ]}
  count(result) > 0
}
