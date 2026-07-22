variable "project_id" {
  type = string
}
variable "restore_project_id" {
  type = string
}
variable "restore_project_name" {
  type = string
}
variable "billing_account_id" {
  type = string
}
variable "folder_id" {
  type = string
}
variable "region" {
  type    = string
  default = "me-central2"

}
variable "kms_key_name" {
  type = string
}
variable "snapshot_disks" {
  description = "Map of attachment names to zonal persistent disk identity."
  type        = map(object({ disk = string, zone = string }))
  default     = {}
}
variable "snapshot_start_time" {
  type    = string
  default = "02:00"

}
variable "snapshot_retention_days" {
  type    = number
  default = 35

}
variable "pitr_enabled" {
  type = bool
}
variable "pitr_transaction_log_retention_days" {
  type    = number
  default = 7

}
variable "vault_retention_days" {
  type    = number
  default = 90

}
variable "backup_writers" {
  type    = set(string)
  default = []

}
variable "restore_operators" {
  type    = set(string)
  default = []

}
variable "labels" {
  type    = map(string)
  default = {}

}





