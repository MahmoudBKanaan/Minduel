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
  type = set(string)
  validation {
    condition     = length(var.zones) >= 2
    error_message = "Administration origin must span at least two zones."

  }
}
variable "network_id" {
  type = string
}
variable "subnetwork_id" {
  type        = string
  description = "Dedicated administration-origin subnet, separate from participant application origins."
}
variable "proxy_only_subnet_cidr" {
  type = string
}
variable "machine_type" {
  type    = string
  default = "e2-standard-2"
}
variable "source_image" {
  type = string
  validation {
    condition     = can(regex("/images/[^/]+$", var.source_image)) && !can(regex("/families/", var.source_image))
    error_message = "source_image must be immutable."

  }
}
variable "boot_disk_kms_key" {
  type = string
}
variable "container_image" {
  type = string
  validation {
    condition     = can(regex("@sha256:[a-f0-9]{64}$", var.container_image))
    error_message = "container_image must be digest pinned."

  }
}
variable "artifact_registry_host" {
  type = string
  validation {
    condition     = can(regex("^[a-z0-9-]+-docker\\.pkg\\.dev$", var.artifact_registry_host))
    error_message = "artifact_registry_host must be an Artifact Registry Docker hostname."

  }
}
variable "container_port" {
  type    = number
  default = 8080
}
variable "health_check_path" {
  type    = string
  default = "/healthz"
}
variable "min_replicas" {
  type    = number
  default = 2
}
variable "max_replicas" {
  type    = number
  default = 10
}
variable "target_cpu_utilization" {
  type    = number
  default = 0.6
}
variable "labels" {
  type    = map(string)
  default = {}
}





