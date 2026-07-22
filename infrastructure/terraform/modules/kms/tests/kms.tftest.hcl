mock_provider "google" {}

variables {
  project_id  = "minduel-staging-001"
  name_prefix = "minduel-staging"
  access_bindings = {
    backend_data = {
      key_category = "data"
      role         = "roles/cloudkms.cryptoKeyEncrypterDecrypter"
      member       = "serviceAccount:backend@example.iam.gserviceaccount.com"















    }
    backend_signing = {
      key_category = "signing"
      role         = "roles/cloudkms.signerVerifier"
      member       = "serviceAccount:identity@example.iam.gserviceaccount.com"















    }















  }
}

run "purpose_separated_protected_keys" {
  command = plan

  assert {
    condition     = length(google_kms_key_ring.this) == 4
    error_message = "Four purpose-separated key rings are required."















  }
  assert {
    condition     = length(google_kms_crypto_key.this) == 4
    error_message = "Data, backup, log and signing keys are required."















  }
  assert {
    condition     = alltrue([for category in ["data", "backups", "logs"] : google_kms_crypto_key.this[category].rotation_period == "7776000s"])
    error_message = "Encryption keys require automatic rotation."















  }
  assert {
    condition     = google_kms_crypto_key.this["signing"].purpose == "ASYMMETRIC_SIGN"
    error_message = "Signing key must not be an encryption key."















  }
  assert {
    condition     = google_kms_crypto_key.this["signing"].version_template[0].algorithm == "EC_SIGN_P256_SHA256"
    error_message = "Approved asymmetric signing algorithm required."















  }
}





