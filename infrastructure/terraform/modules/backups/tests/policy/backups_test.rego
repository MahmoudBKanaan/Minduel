package minduel.terraform.backups
import rego.v1
test_immutable_private_vault if {
  count(deny with input as {"resource_changes": [{"type": "google_storage_bucket", "change": {"after": {"public_access_prevention": "enforced", "retention_policy": [{"is_locked": true}]}}}]}) == 0
}
