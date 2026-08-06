package minduel.terraform.backups
import rego.v1
test_immutable_private_vault if {
  result := deny with input as {"resource_changes": [{"type": "google_storage_bucket", "change": {"after": {"public_access_prevention": "enforced", "retention_policy": [{"is_locked": true}]}}}]}
  "backup location is not legally approved" in result
  "backup bucket requires customer-managed encryption" in result
}
test_approved_encrypted_location if {
  result := deny with input as {"resource_changes": [{"type": "google_storage_bucket", "change": {"after": {
    "public_access_prevention": "enforced",
    "retention_policy": [{"is_locked": true}],
    "location": "me-central2",
    "encryption": [{"default_kms_key_name": "projects/example/cryptoKeys/backups"}]
  }}}]}
  count(result) == 0
}
