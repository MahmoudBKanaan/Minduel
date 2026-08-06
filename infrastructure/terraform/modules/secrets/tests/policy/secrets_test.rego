package minduel.terraform.secrets

import rego.v1

test_regional_cmek_secret if {
  result := deny with input as {"resource_changes": [{"type": "google_secret_manager_secret", "change": {"after": {"replication": [{"user_managed": [{"replicas": [{"customer_managed_encryption": [{"kms_key_name": "kms"}]}]}]}]}}}]}
  count(result) == 0
}

test_administrative_role_denied if {
  "secret administrative workload role forbidden" in deny with input as {"resource_changes": [{"type": "google_secret_manager_secret_iam_member", "change": {"after": {"role": "roles/secretmanager.admin"}}}]}
}
