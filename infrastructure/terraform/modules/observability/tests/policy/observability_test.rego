package minduel.terraform.observability
import rego.v1
test_private_cmek_archive if {
  result := deny with input as {"resource_changes": [{"type": "google_storage_bucket", "change": {"after": {"public_access_prevention": "enforced", "encryption": [{"default_kms_key_name": "kms"}]}}}]}
  count(result) == 0
}
