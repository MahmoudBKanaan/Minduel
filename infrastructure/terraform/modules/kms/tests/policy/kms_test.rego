package minduel.terraform.kms

import rego.v1

test_secure_encryption_key if {
  count(deny with input as {"resource_changes": [{"name": "data", "type": "google_kms_crypto_key", "change": {"after": {"purpose": "ENCRYPT_DECRYPT", "rotation_period": "7776000s", "destroy_scheduled_duration": "2592000s"}}}]}) == 0
}

test_unrotated_encryption_key_denied if {
  "symmetric key rotation required" in deny with input as {"resource_changes": [{"name": "data", "type": "google_kms_crypto_key", "change": {"after": {"purpose": "ENCRYPT_DECRYPT", "rotation_period": null, "destroy_scheduled_duration": "2592000s"}}}]}
}
