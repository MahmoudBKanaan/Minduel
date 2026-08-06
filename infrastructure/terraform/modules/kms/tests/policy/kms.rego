package minduel.terraform.kms

import rego.v1

deny contains "KMS destroy protection required" if {
  resource := input.resource_changes[_]
  resource.type == "google_kms_crypto_key"
  not destroy_schedule_configured(resource)
}

deny contains "symmetric key rotation required" if {
  resource := input.resource_changes[_]
  resource.type == "google_kms_crypto_key"
  resource.change.after.purpose == "ENCRYPT_DECRYPT"
  not rotation_configured(resource)
}

deny contains "signing must be asymmetric" if {
  resource := input.resource_changes[_]
  resource.type == "google_kms_crypto_key"
  endswith(resource.name, "signing")
  resource.change.after.purpose != "ASYMMETRIC_SIGN"
}

destroy_schedule_configured(resource) if {
  value := resource.change.after.destroy_scheduled_duration
  value != null
  value != ""
}

rotation_configured(resource) if {
  value := resource.change.after.rotation_period
  value != null
  value != ""
}
