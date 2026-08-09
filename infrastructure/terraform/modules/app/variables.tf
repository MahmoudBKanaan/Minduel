variable "project_id" {
  type = string
}
variable "name" {
  type = string
  validation {
    condition     = can(regex("^[a-z][a-z0-9-]{2,40}$", var.name))
    error_message = "name must be a valid lowercase resource prefix."

  }
}
variable "region" {
  type    = string
  default = "me-central2"
}
variable "zones" {
  type        = set(string)
  description = "At least two approved zones in region."
  validation {
    condition     = length(var.zones) >= 2
    error_message = "A regional MIG requires at least two zones."

  }
}
variable "subnetwork_id" {
  type = string
}
variable "machine_type" {
  type    = string
  default = "e2-standard-4"
}
variable "source_image" {
  type        = string
  description = "Immutable approved Container-Optimized OS image self-link."
  validation {
    condition     = can(regex("/images/[^/]+$", var.source_image)) && !can(regex("/families/", var.source_image))
    error_message = "source_image must reference an immutable image, not a family."

  }
}
variable "boot_disk_size_gb" {
  type    = number
  default = 30
}
variable "boot_disk_kms_key" {
  type        = string
  description = "Regional CMEK CryptoKey self-link for boot disks."
}
variable "container_image" {
  type        = string
  description = "Spring Boot container reference pinned by sha256 digest."
  validation {
    condition     = can(regex("@sha256:[a-f0-9]{64}$", var.container_image))
    error_message = "container_image must be pinned by sha256 digest."

  }
}
variable "signature_verifier_image" {
  type        = string
  description = "Digest-pinned cosign verifier image."
  validation {
    condition     = can(regex("@sha256:[a-f0-9]{64}$", var.signature_verifier_image))
    error_message = "signature_verifier_image must be digest pinned."

  }
}
variable "container_signing_public_key_secret_id" {
  type = string
}
variable "runtime_uid" {
  type    = number
  default = 65532
  validation {
    condition     = var.runtime_uid >= 10000
    error_message = "Runtime UID must be an unprivileged high-numbered UID."

  }
}
variable "artifact_registry_host" {
  type        = string
  description = "Exact approved Artifact Registry hostname used for Docker authentication."
  validation {
    condition     = can(regex("^[a-z0-9-]+-docker\\.pkg\\.dev$", var.artifact_registry_host))
    error_message = "artifact_registry_host must be an Artifact Registry Docker hostname."

  }
}
variable "container_port" {
  type    = number
  default = 9000
}
variable "health_check_path" {
  type    = string
  default = "/actuator/health/readiness"
}
variable "min_replicas" {
  type    = number
  default = 2
}
variable "max_replicas" {
  type    = number
  default = 20
}
variable "autoscaling_enabled" {
  type        = bool
  default     = false
  description = "Disabled until controlled load evidence establishes safe limits."
}
variable "capacity_evidence_id" {
  type    = string
  default = null
}
variable "target_cpu_utilization" {
  type    = number
  default = 0.6
}
variable "initial_delay_seconds" {
  type    = number
  default = 180
}
variable "service_account_roles" {
  type = set(string)
  default = [
    "roles/artifactregistry.reader",
    "roles/logging.logWriter",
    "roles/monitoring.metricWriter",
  ]
  validation {
    condition     = alltrue([for role in var.service_account_roles : !endswith(role, "/owner") && !endswith(role, "/editor")])
    error_message = "Primitive owner/editor roles are forbidden."

  }
}
variable "runtime_environment" {
  type        = map(string)
  default     = {}
  description = "Non-secret environment values only; secrets are fetched at runtime through approved identities."
  sensitive   = true
}
variable "labels" {
  type    = map(string)
  default = {}
}





