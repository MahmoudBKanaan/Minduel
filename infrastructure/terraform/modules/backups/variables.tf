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
  description = "Dedicated backup encryption key; it must not be the primary data key."
  type        = string
}
variable "primary_data_kms_key_name" {
  description = "Primary data key used only to prove key separation."
  type        = string
}
variable "backup_key_rotation_owner" {
  description = "Named group responsible for scheduled and emergency backup-key rotation."
  type        = string
  validation {
    condition     = can(regex("^group:", var.backup_key_rotation_owner))
    error_message = "Backup-key rotation ownership must be assigned to a controlled group."
  }
}
variable "approved_backup_locations" {
  description = "Locations approved by Legal/Privacy for backup storage or replication."
  type        = set(string)
  default     = ["me-central2"]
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
  validation {
    condition     = var.snapshot_retention_days == 35
    error_message = "Database snapshots must use exactly 35-day rolling retention."
  }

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
  default = 35
  validation {
    condition     = var.vault_retention_days == 35
    error_message = "Database backup vault objects must expire through the approved 35-day rolling policy."
  }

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
variable "protected_backup_classes" {
  description = "Non-database backup copies and their approved finite retention."
  type = map(object({
    retention_days = number
    location       = string
  }))
  default = {
    object_storage   = { retention_days = 35, location = "me-central2" }
    configuration    = { retention_days = 35, location = "me-central2" }
    terraform_state  = { retention_days = 35, location = "me-central2" }
    secrets_metadata = { retention_days = 35, location = "me-central2" }
    audit_artefacts  = { retention_days = 1825, location = "me-central2" }
  }
  validation {
    condition = alltrue([
      for policy in values(var.protected_backup_classes) :
      policy.retention_days > 0 && policy.retention_days <= 1825
    ])
    error_message = "Every protected backup class requires finite retention of no more than five years."
  }
}





