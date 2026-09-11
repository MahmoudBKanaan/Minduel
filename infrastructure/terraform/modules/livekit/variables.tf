variable "project_id" {
  type = string
}
variable "name" {
  type = string
}
variable "region" {
  type    = string
  default = "me-central2"
}
variable "zones" {
  type = set(string)
}
variable "network_id" {
  type = string
}
variable "subnetwork_id" {
  type = string
}
variable "source_image" {
  type = string
  validation {
    condition     = can(regex("/images/[^/]+$", var.source_image)) && !can(regex("/families/", var.source_image))
    error_message = "source_image must be immutable."

  }
}
variable "container_image" {
  type = string
  validation {
    condition     = can(regex("livekit-server:v1\\.13\\.[0-9]+@sha256:[a-f0-9]{64}$", var.container_image))
    error_message = "LiveKit 1.13 image must be digest pinned."

  }
}
variable "boot_disk_kms_key" {
  type = string
}
variable "redis_tls_endpoint" {
  type = string
  validation {
    condition     = can(regex("^[a-z0-9.-]+:[0-9]{2,5}$", var.redis_tls_endpoint))
    error_message = "Private Redis endpoint must be host:port."

  }
}
variable "redis_auth_secret_id" {
  type = string
}
variable "redis_ca_secret_id" {
  type = string
}
variable "livekit_keys_secret_id" {
  type = string
}
variable "machine_type" {
  type    = string
  default = "c3-standard-4"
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
  type    = bool
  default = false

}
variable "capacity_evidence_id" {
  type    = string
  default = null

}
variable "labels" {
  type    = map(string)
  default = {}
}





