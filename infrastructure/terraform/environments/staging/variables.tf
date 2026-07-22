variable "project_id" {
  type = string
}
variable "deployment_service_account" {
  type = string
}
variable "region" {
  type    = string
  default = "me-central2"

}
variable "zones" {
  type = set(string)
}
variable "app_subnetwork_id" {
  type = string
}
variable "admin_network_id" {
  type = string
}
variable "admin_subnetwork_id" {
  type = string
}
variable "admin_proxy_only_subnet_cidr" {
  type = string
}
variable "source_image" {
  type = string
}
variable "boot_disk_kms_key" {
  type = string
}
variable "artifact_registry_host" {
  type = string
}
variable "backend_image" {
  type = string
}
variable "admin_image" {
  type = string
}
variable "signature_verifier_image" {
  type = string
}
variable "container_signing_public_key_secret_id" {
  type = string
}





