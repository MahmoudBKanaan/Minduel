package minduel.terraform.ci_identity

import rego.v1

test_restricted_provider if {
  result := deny with input as {"resource_changes": [{"type": "google_iam_workload_identity_pool_provider", "change": {"after": {"attribute_condition": "assertion.repository_id == '1' && assertion.repository_owner_id == '2'"}}}]}
  count(result) == 0}

test_service_account_key_denied if {
  "service account keys are forbidden" in deny with input as {"resource_changes": [{"type": "google_service_account_key", "change": {"after": {}}}]}
}
