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
    error_message = "source_image must reference an immutable image."

  }
}
variable "container_image" {
  type = string
  validation {
    condition     = can(regex("@sha256:[a-f0-9]{64}$", var.container_image))
    error_message = "coturn image must be digest pinned."

  }
}
variable "boot_disk_kms_key" {
  type = string
}
variable "auth_secret_id" {
  type = string
}
variable "tls_certificate_secret_id" {
  type = string
}
variable "tls_private_key_secret_id" {
  type = string
}
variable "realm" {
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
  default = 12

}
variable "autoscaling_enabled" {
  type    = bool
  default = false

}
variable "capacity_evidence_id" {
  type    = string
  default = null

}
variable "user_quota" {
  type    = number
  default = 12

}
variable "total_quota" {
  type    = number
  default = 10000

}
variable "max_bps" {
  type    = number
  default = 128000

}
variable "relay_min_port" {
  type    = number
  default = 49160

}
variable "relay_max_port" {
  type    = number
  default = 49200

}
variable "labels" {
  type    = map(string)
  default = {}

}





