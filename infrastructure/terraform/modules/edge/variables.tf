variable "project_id" {
  type = string
}
variable "name" {
  type = string
  validation {
    condition     = can(regex("^[a-z][a-z0-9-]{2,40}$", var.name))
    error_message = "name must be a valid lowercase resource prefix."

  }
}
variable "region" {
  type    = string
  default = "me-central2"
}
variable "network_id" {
  type        = string
  description = "Custom VPC ID from the network module."
}
variable "frontend_subnet_id" {
  type        = string
  description = "Regional workload/frontend subnet; never the proxy-only subnet."
}
variable "proxy_only_subnet_id" {
  type        = string
  description = "Dependency proving the regional managed proxy path exists."
}
variable "domain" {
  type = string
  validation {
    condition     = can(regex("^[a-z0-9](?:[a-z0-9.-]*[a-z0-9])$", var.domain))
    error_message = "domain must be a normalized DNS hostname."

  }
}
variable "dns_zone_name" {
  type        = string
  description = "Stable Cloud DNS managed-zone resource name."
}
variable "dns_zone_dns_name" {
  type        = string
  description = "Authoritative zone suffix including the trailing dot."
  validation {
    condition     = endswith(var.dns_zone_dns_name, ".")
    error_message = "dns_zone_dns_name must end with a dot."

  }
}
variable "backend_groups" {
  type        = set(string)
  description = "Regional MIG instance-group or NEG self-links; a regional MIG must span at least two zones."
  validation {
    condition     = length(var.backend_groups) >= 1
    error_message = "At least one regional multi-zone backend group is required."

  }
}
variable "backend_protocol" {
  type    = string
  default = "HTTP"
  validation {
    condition     = contains(["HTTP", "HTTPS", "HTTP2"], var.backend_protocol)
    error_message = "backend_protocol must be HTTP, HTTPS or HTTP2."

  }
}
variable "backend_port_name" {
  type    = string
  default = "http"
}
variable "health_check_port" {
  type    = number
  default = 8080
}
variable "health_check_path" {
  type    = string
  default = "/actuator/health/readiness"
}
variable "cloud_armor_preview" {
  type        = bool
  default     = false
  description = "Production must use false; preview is for controlled tuning only."
}
variable "labels" {
  type    = map(string)
  default = {}
}





