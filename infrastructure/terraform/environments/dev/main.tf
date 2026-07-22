resource "terraform_data" "environment_boundary" {
  lifecycle {
    precondition {
      condition     = can(regex("(^|-)dev($|-)", var.project_id)) && can(regex("dev", var.deployment_service_account)) && !can(regex("prod", var.deployment_service_account))
      error_message = "Development must use its own project and non-production deployment identity."















    }















  }
}





