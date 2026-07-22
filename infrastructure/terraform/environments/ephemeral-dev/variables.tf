variable "project_id" {
  type = string
}
variable "region" {
  type    = string
  default = "me-central2"

}
variable "zone" {
  type    = string
  default = "me-central2-a"

}
variable "run_id" {
  type = string
  validation {
    condition     = can(regex("^[0-9]+-[0-9]+$", var.run_id))
    error_message = "run_id must be GitHub run-attempt form."



  }
}
variable "source_image" {
  type = string
}
variable "boot_disk_kms_key" {
  type = string
}
variable "test_image" {
  type = string
  validation {
    condition     = can(regex("@sha256:[a-f0-9]{64}$", var.test_image))
    error_message = "test_image must be digest pinned."



  }
}
variable "smoke_source_cidr" {
  type = string
}





