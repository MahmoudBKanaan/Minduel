resource "terraform_data" "environment_boundary" {
  lifecycle {
    precondition {
      condition     = can(regex("staging", var.project_id)) && can(regex("staging", var.deployment_service_account)) && !can(regex("prod", var.deployment_service_account))
      error_message = "Staging must use its own project and non-production deployment identity."















    }















  }
}

module "app" {
  source = "../../modules/app"

  project_id                             = var.project_id
  name                                   = "minduel-staging-app"
  region                                 = var.region
  zones                                  = var.zones
  subnetwork_id                          = var.app_subnetwork_id
  source_image                           = var.source_image
  boot_disk_kms_key                      = var.boot_disk_kms_key
  container_image                        = var.backend_image
  signature_verifier_image               = var.signature_verifier_image
  container_signing_public_key_secret_id = var.container_signing_public_key_secret_id
  artifact_registry_host                 = var.artifact_registry_host
  autoscaling_enabled                    = false
  labels = { environment = "staging"







  }
}

module "admin" {
  source = "../../modules/admin"

  project_id             = var.project_id
  name                   = "minduel-staging-admin"
  region                 = var.region
  zones                  = var.zones
  network_id             = var.admin_network_id
  subnetwork_id          = var.admin_subnetwork_id
  proxy_only_subnet_cidr = var.admin_proxy_only_subnet_cidr
  source_image           = var.source_image
  boot_disk_kms_key      = var.boot_disk_kms_key
  container_image        = var.admin_image
  artifact_registry_host = var.artifact_registry_host
  labels = { environment = "staging"







  }
}





