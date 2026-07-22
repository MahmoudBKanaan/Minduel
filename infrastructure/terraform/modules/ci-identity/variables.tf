variable "project_id" {
  type = string
}
variable "pool_id" {
  type    = string
  default = "github-actions"
  validation {
    condition     = can(regex("^[a-z][a-z0-9-]{3,31}$", var.pool_id))
    error_message = "pool_id must be a valid Workload Identity Pool identifier."

  }
}
variable "provider_id" {
  type    = string
  default = "github"
}
variable "service_account_id" {
  type    = string
  default = "github-actions-ci"
}
variable "github_repository" {
  type        = string
  description = "Case-sensitive GitHub repository in owner/name form."
  validation {
    condition     = can(regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$", var.github_repository))
    error_message = "github_repository must use owner/name form."

  }
}
variable "github_repository_id" {
  type        = string
  description = "Immutable numeric GitHub repository ID, preventing name-reuse takeover."
  validation {
    condition     = can(regex("^[0-9]+$", var.github_repository_id))
    error_message = "github_repository_id must be numeric."

  }
}
variable "github_repository_owner_id" {
  type        = string
  description = "Immutable numeric GitHub repository-owner ID."
  validation {
    condition     = can(regex("^[0-9]+$", var.github_repository_owner_id))
    error_message = "github_repository_owner_id must be numeric."

  }
}
variable "allowed_refs" {
  type        = set(string)
  description = "Exact protected branch or tag refs allowed to obtain cloud credentials."
  validation {
    condition     = length(var.allowed_refs) > 0 && alltrue([for ref in var.allowed_refs : can(regex("^refs/(heads|tags)/[A-Za-z0-9._/-]+$", ref))])
    error_message = "At least one exact Git ref is required; wildcard refs are forbidden."

  }
}
variable "require_protected_release_tag" {
  type    = bool
  default = false
}
variable "protected_environment" {
  type    = string
  default = "production"
}
variable "service_account_roles" {
  type        = set(string)
  description = "Project roles granted to the federated CI service account."
  default     = []
  validation {
    condition = alltrue([
      for role in var.service_account_roles :
      startswith(role, "roles/") &&
      !contains([
        "roles/owner",
        "roles/editor",
        "roles/iam.serviceAccountAdmin",
        "roles/iam.serviceAccountKeyAdmin",
        "roles/resourcemanager.projectIamAdmin",
      ], role)
    ])
    error_message = "Primitive and identity-administration roles are forbidden for CI."

  }
}





