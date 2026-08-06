variable "project_id" {
  type = string
}
variable "name" {
  type = string
  validation {
    condition     = can(regex("^[a-z][a-z0-9-]{2,40}$", var.name))
    error_message = "name must be a valid lowercase Cloud SQL instance name."

  }
}
variable "region" {
  type    = string
  default = "me-central2"

}
variable "private_network_id" {
  type = string
}
variable "private_service_connection" {
  type        = string
  description = "Network module Private Service Access peering; used as an explicit dependency."
}
variable "kms_key_name" {
  type = string
}
variable "tier" {
  type    = string
  default = "db-perf-optimized-N-4"

}
variable "edition" {
  type    = string
  default = "ENTERPRISE_PLUS"

}
variable "disk_size_gb" {
  type    = number
  default = 100

}
variable "disk_autoresize_limit_gb" {
  type    = number
  default = 1000

}
variable "backup_retention_count" {
  type    = number
  default = 35
  validation {
    condition     = var.backup_retention_count == 35
    error_message = "Database backup retention must be exactly 35 rolling backups; indefinite snapshots are prohibited."
  }

}
variable "transaction_log_retention_days" {
  type    = number
  default = 7

}
variable "transaction_log_archive_interval_minutes" {
  description = "Maximum permitted transaction-log archive/recovery-point interval."
  type        = number
  default     = 15
  validation {
    condition     = var.transaction_log_archive_interval_minutes > 0 && var.transaction_log_archive_interval_minutes <= 15
    error_message = "The production database RPO must be 15 minutes or better."
  }
}
variable "maintenance_day" {
  type    = number
  default = 7

}
variable "maintenance_hour_utc" {
  type    = number
  default = 1

}
variable "notification_channels" {
  type    = list(string)
  default = []

}
variable "labels" {
  type    = map(string)
  default = {}

}





