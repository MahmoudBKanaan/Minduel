variable "project_id" {
  type = string
}
variable "name_prefix" {
  type = string
  validation {
    condition     = can(regex("^[a-z][a-z0-9-]{2,30}$", var.name_prefix))
    error_message = "name_prefix must be a valid lowercase KMS prefix."

  }
}
variable "location" {
  type    = string
  default = "me-central2"
}
variable "protection_level" {
  type    = string
  default = "HSM"
  validation {
    condition     = contains(["HSM", "SOFTWARE"], var.protection_level)
    error_message = "Only HSM or SOFTWARE protection levels are supported."

  }
}
variable "rotation_period" {
  type    = string
  default = "7776000s"
}
variable "destroy_scheduled_duration" {
  type    = string
  default = "2592000s"
}
variable "labels" {
  type    = map(string)
  default = {}
}
variable "access_bindings" {
  description = "Named least-privilege workload bindings to a controlled key category."
  type = map(object({
    key_category = string
    role         = string
    member       = string
  }))
  default = {}
  validation {
    condition = alltrue([
      for binding in values(var.access_bindings) :
      contains(["data", "backups", "logs", "signing"], binding.key_category) &&
      contains([
        "roles/cloudkms.cryptoKeyEncrypterDecrypter",
        "roles/cloudkms.signerVerifier",
        "roles/cloudkms.publicKeyViewer",
      ], binding.role) &&
      can(regex("^(serviceAccount|group):", binding.member))
    ])
    error_message = "KMS bindings must target a controlled key, approved role and workload/group member."

  }
}





