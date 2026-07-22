variable "project_id" {
  type = string
}
variable "deployment_service_account" {
  type = string
}
variable "github_repository" {
  type = string
}
variable "github_repository_id" {
  type = string
}
variable "github_repository_owner_id" {
  type = string
}
variable "network_id" {
  type = string
}
variable "private_zone_name" {
  type    = string
  default = "minduel-internal"

}
variable "private_dns_suffix" {
  type    = string
  default = "internal.minduel."

}
variable "private_addresses" {
  type = object({ database = string, redis = string, observability = string, services = string })
}
variable "public_zone_name" {
  type = string
}
variable "public_dns_suffix" {
  type = string
}
variable "public_addresses" {
  type = object({ api = string, media = string, admin = string })
}
variable "approved_transfer_location_values" {
  type        = map(string)
  default     = {}
  description = "Map of approved transfer-record ID to an additional Org Policy location value."
  validation {
    condition     = alltrue([for approval_id, location in var.approved_transfer_location_values : can(regex("^TR-[0-9]{4,}$", approval_id)) && startswith(location, "in:")])
    error_message = "Every location exception requires an explicit TR-nnnn approval identifier."

  }
}
variable "application_zones" {
  type    = set(string)
  default = ["me-central2-a", "me-central2-b"]

}
variable "livekit_zones" {
  type    = set(string)
  default = ["me-central2-a", "me-central2-b"]

}
variable "turn_zones" {
  type    = set(string)
  default = ["me-central2-a", "me-central2-b"]

}
variable "autoscaling_capacity" {
  description = "Disabled placeholders until measured CAP evidence sets service-specific limits."
  type        = map(object({ enabled = bool, evidence_id = optional(string), min_replicas = optional(number), max_replicas = optional(number) }))
  default = {
    application = { enabled = false



    }
    livekit = { enabled = false



    }
    turn = { enabled = false



    }

  }
}
variable "dammam_commercial_gate" {
  description = "External evidence gate for CNTXT/Google access, legal transfer review and service availability."
  type = object({
    status                        = string
    commercial_access_evidence    = optional(string)
    legal_transfer_evidence       = optional(string)
    service_availability_evidence = optional(string)
  })
  default = { status = "NOT_READY"

  }
}





