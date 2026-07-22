variable "project_id" {
  description = "Globally unique Google Cloud project ID."
  type        = string
  validation {
    condition     = can(regex("^[a-z][a-z0-9-]{4,28}[a-z0-9]$", var.project_id))
    error_message = "project_id must be a valid immutable Google Cloud project ID."















  }
}

variable "project_name" {
  description = "Human-readable project name."
  type        = string
  validation {
    condition     = length(trimspace(var.project_name)) >= 4 && length(var.project_name) <= 30
    error_message = "project_name must contain 4 to 30 characters."















  }
}

variable "create_project" {
  description = "Create the project; false adopts an existing project without changing its parent."
  type        = bool
  default     = true
}

variable "billing_account_id" {
  description = "Billing account used for project creation and budget enforcement."
  type        = string
  sensitive   = true
  validation {
    condition     = can(regex("^[0-9A-F]{6}-[0-9A-F]{6}-[0-9A-F]{6}$", var.billing_account_id))
    error_message = "billing_account_id must use the Google billing-account identifier format."















  }
}

variable "organization_id" {
  description = "Organization parent ID. Exactly one of organization_id or folder_id is required when creating."
  type        = string
  default     = null
}

variable "folder_id" {
  description = "Folder parent ID, without the folders/ prefix."
  type        = string
  default     = null
}

variable "labels" {
  description = "Mandatory governance labels; environment, owner and data_classification are added separately."
  type        = map(string)
  default     = {}
}

variable "environment" {
  type = string
  validation {
    condition     = contains(["development", "staging", "production"], var.environment)
    error_message = "environment must be development, staging or production."















  }
}

variable "owner" {
  description = "Stable lowercase accountable owner label."
  type        = string
  validation {
    condition     = can(regex("^[a-z0-9_-]{3,63}$", var.owner))
    error_message = "owner must be a lowercase label-safe identifier."















  }
}

variable "data_classification" {
  type    = string
  default = "confidential"
  validation {
    condition     = contains(["internal", "confidential", "restricted"], var.data_classification)
    error_message = "data_classification must be internal, confidential or restricted."















  }
}

variable "enabled_apis" {
  description = "APIs enabled without disabling them on module destroy."
  type        = set(string)
  default = [
    "artifactregistry.googleapis.com",
    "billingbudgets.googleapis.com",
    "certificatemanager.googleapis.com",
    "cloudresourcemanager.googleapis.com",
    "compute.googleapis.com",
    "dns.googleapis.com",
    "iam.googleapis.com",
    "iamcredentials.googleapis.com",
    "logging.googleapis.com",
    "monitoring.googleapis.com",
    "secretmanager.googleapis.com",
    "servicenetworking.googleapis.com",
    "serviceusage.googleapis.com",
  ]
}

variable "monthly_budget_amount" {
  description = "Monthly project budget. Zero is forbidden."
  type        = number
  validation {
    condition     = var.monthly_budget_amount > 0
    error_message = "monthly_budget_amount must be positive."















  }
}

variable "budget_currency_code" {
  type    = string
  default = "USD"
  validation {
    condition     = can(regex("^[A-Z]{3}$", var.budget_currency_code))
    error_message = "budget_currency_code must be an ISO-style three-letter uppercase code."















  }
}

variable "budget_thresholds" {
  type    = set(number)
  default = [0.5, 0.75, 0.9, 1.0]
  validation {
    condition     = length(var.budget_thresholds) >= 2 && alltrue([for value in var.budget_thresholds : value > 0 && value <= 1])
    error_message = "budget_thresholds must contain at least two values in (0,1]."















  }
}

variable "budget_notification_channels" {
  description = "Monitoring notification channel resource IDs."
  type        = list(string)
  default     = []
}

variable "cost_category_budgets" {
  description = "Monthly budgets and Cloud Billing service filters for every required cost domain."
  type = map(object({
    amount   = number
    services = set(string)
  }))
  validation {
    condition = (
      toset(keys(var.cost_category_budgets)) == toset(["compute", "database", "redis", "egress", "turn", "observability", "notifications"]) &&
      alltrue([for budget in values(var.cost_category_budgets) : budget.amount > 0 && length(budget.services) > 0 && alltrue([for service in budget.services : startswith(service, "services/")])])
    )
    error_message = "Budgets for compute, database, Redis, egress, TURN, observability and notifications are mandatory with positive amounts and service filters."















  }
}

variable "audit_log_sink_destination" {
  description = "Optional approved Logging sink destination, for example a regional log bucket."
  type        = string
  default     = null
}

variable "audit_log_retention_filter" {
  type        = string
  default     = "logName:\"cloudaudit.googleapis.com\""
  description = "Filter for the controlled audit export sink."
}





