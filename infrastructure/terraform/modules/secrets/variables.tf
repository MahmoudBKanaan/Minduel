variable "project_id" {
  type = string
}
variable "location" {
  type    = string
  default = "me-central2"
}
variable "kms_key_name" {
  type        = string
  description = "CMEK used for every regional Secret Manager replica."
}
variable "secrets" {
  description = "Secret metadata only. Secret payloads must be added outside Terraform through an approved workflow."
  type = map(object({
    labels              = optional(map(string), {})
    rotation_period     = optional(string)
    next_rotation_time  = optional(string)
    rotation_topic      = optional(string)
    version_destroy_ttl = optional(string, "604800s")
  }))
  validation {
    condition     = alltrue([for name in keys(var.secrets) : can(regex("^[a-zA-Z][a-zA-Z0-9_-]{2,254}$", name))])
    error_message = "Secret IDs must use the approved Secret Manager identifier format."

  }
}
variable "workload_access" {
  description = "Named additive Secret Accessor grants; primitive and administrative roles are forbidden."
  type = map(object({
    secret_id = string
    member    = string
  }))
  default = {}
  validation {
    condition = alltrue([
      for access in values(var.workload_access) :
      contains(keys(var.secrets), access.secret_id) &&
      can(regex("^(serviceAccount|group):", access.member))
    ])
    error_message = "Every access grant must reference a declared secret and approved workload/group principal."

  }
}
variable "labels" {
  type    = map(string)
  default = {}
}





