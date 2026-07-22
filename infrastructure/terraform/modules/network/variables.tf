variable "project_id" {
  type        = string
  description = "Project that already has Compute, DNS and Service Networking APIs enabled."
}

variable "name" {
  type        = string
  description = "Lowercase network name prefix."
  validation {
    condition     = can(regex("^[a-z][a-z0-9-]{2,40}$", var.name))
    error_message = "name must be a valid lowercase GCP resource prefix."















  }
}

variable "region" {
  type        = string
  default     = "me-central2"
  description = "Approved primary region; me-central2 is the Saudi baseline."
  validation {
    condition     = can(regex("^[a-z]+-[a-z]+[0-9]$", var.region))
    error_message = "region must be a valid Google Cloud region identifier."















  }
}

variable "routing_mode" {
  type    = string
  default = "REGIONAL"
  validation {
    condition     = contains(["REGIONAL", "GLOBAL"], var.routing_mode)
    error_message = "routing_mode must be REGIONAL or GLOBAL."















  }
}

variable "subnets" {
  description = "Private workload subnets keyed by stable logical name."
  type = map(object({
    cidr                  = string
    purpose               = optional(string, "PRIVATE")
    role                  = optional(string, null)
    private_google_access = optional(bool, true)
    flow_sampling         = optional(number, 0.5)
    secondary_ip_ranges   = optional(map(string), {})
  }))
  validation {
    condition = length(var.subnets) >= 2 && alltrue([
      for subnet in var.subnets : can(cidrhost(subnet.cidr, 1)) && subnet.flow_sampling >= 0.1 && subnet.flow_sampling <= 1
    ])
    error_message = "At least two valid private subnets with flow sampling in [0.1,1] are required."















  }
}

variable "proxy_only_subnet_cidr" {
  type        = string
  description = "Dedicated /23 recommended for the regional managed HTTPS proxy fleet."
  validation {
    condition     = can(cidrhost(var.proxy_only_subnet_cidr, 1))
    error_message = "proxy_only_subnet_cidr must be valid CIDR."















  }
}

variable "private_service_access_prefix_length" {
  type    = number
  default = 20
  validation {
    condition     = var.private_service_access_prefix_length >= 16 && var.private_service_access_prefix_length <= 24
    error_message = "Private service access prefix must be between /16 and /24."















  }
}

variable "nat_ip_count" {
  type    = number
  default = 2
  validation {
    condition     = var.nat_ip_count >= 1 && var.nat_ip_count <= 8
    error_message = "nat_ip_count must be between 1 and 8."















  }
}

variable "nat_min_ports_per_vm" {
  type    = number
  default = 128
}

variable "backend_target_tags" {
  type        = set(string)
  default     = ["minduel-backend"]
  description = "Only these tagged instances receive proxy and health-check traffic."
}

variable "backend_ports" {
  type    = set(string)
  default = ["8080"]
}

variable "internal_allowed_ports" {
  type = list(object({
    protocol = string
    ports    = set(string)
  }))
  default = [
    { protocol = "tcp", ports = ["5432", "6379"] },
  ]
}

variable "enable_iap_ssh" {
  type    = bool
  default = false
}

variable "labels" {
  type    = map(string)
  default = {}
}





