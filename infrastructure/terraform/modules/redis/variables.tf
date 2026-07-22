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
  type = list(string)
  validation {
    condition     = length(var.zones) == 3
    error_message = "Exactly three fault-domain-separated zones are required."

  }
}
variable "network_id" {
  type = string
}
variable "subnetwork_id" {
  type = string
}
variable "node_cidr" {
  type = string
}
variable "client_source_ranges" {
  type = set(string)
}
variable "machine_type" {
  type    = string
  default = "e2-standard-4"
}
variable "source_image" {
  type = string
}
variable "boot_disk_kms_key" {
  type = string
}
variable "data_disk_size_gb" {
  type    = number
  default = 50
}
variable "container_image" {
  type = string
  validation {
    condition     = can(regex("redis:8\\.8[^@]*@sha256:[a-f0-9]{64}$", var.container_image))
    error_message = "Redis image must be version 8.8 and digest pinned."

  }
}
variable "auth_secret_id" {
  type = string
}
variable "tls_ca_secret_id" {
  type = string
}
variable "tls_certificate_secret_id" {
  type = string
}
variable "tls_private_key_secret_id" {
  type = string
}
variable "maxmemory_mb" {
  type    = number
  default = 2048
}
variable "notification_channels" {
  type    = list(string)
  default = []
}
variable "labels" {
  type    = map(string)
  default = {}
}





