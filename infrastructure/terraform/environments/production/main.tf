data "google_project" "production" {
  project_id = var.project_id
}

module "release_ci_identity" {
  source = "../../modules/ci-identity"

  project_id                    = var.project_id
  pool_id                       = "github-release"
  provider_id                   = "protected-release"
  service_account_id            = "github-release-deploy"
  github_repository             = var.github_repository
  github_repository_id          = var.github_repository_id
  github_repository_owner_id    = var.github_repository_owner_id
  allowed_refs                  = ["refs/tags/v0-placeholder"]
  require_protected_release_tag = true
  protected_environment         = "production"
  service_account_roles         = ["roles/compute.instanceAdmin.v1", "roles/iam.serviceAccountUser"]
}

resource "terraform_data" "production_boundary" {
  lifecycle {
    precondition {
      condition     = can(regex("prod", var.project_id)) && can(regex("prod", var.deployment_service_account))
      error_message = "Production requires its dedicated project and production-only deployment identity."



    }
    precondition {
      condition = alltrue([
        for capacity in values(var.autoscaling_capacity) :
        !capacity.enabled ? true : try(
          can(regex("^CAP-[0-9]{4,}$", capacity.evidence_id)) && capacity.max_replicas >= capacity.min_replicas,
          false
        )
      ])
      error_message = "Production autoscaling remains disabled until measured CAP evidence supplies valid limits."



    }
    precondition {
      condition = var.dammam_commercial_gate.status == "READY" && alltrue([
        for evidence in [
          var.dammam_commercial_gate.commercial_access_evidence,
          var.dammam_commercial_gate.legal_transfer_evidence,
          var.dammam_commercial_gate.service_availability_evidence,
        ] : try(can(regex("^EXT-[0-9]{4,}$", evidence)), false)
      ])
      error_message = "Production is blocked until CNTXT/Google Dammam access, legal transfer review and final service availability have accepted EXT-nnnn evidence."



    }
    precondition {
      condition = alltrue([
        for zones in [var.application_zones, var.livekit_zones, var.turn_zones] :
        length(zones) >= 2 && alltrue([for zone in zones : startswith(zone, "me-central2-")])
      ])
      error_message = "Application, LiveKit and TURN require at least two Dammam zones where supported."



    }

  }
}

resource "google_org_policy_policy" "resource_locations" {
  name   = "projects/${data.google_project.production.number}/policies/gcp.resourceLocations"
  parent = "projects/${data.google_project.production.number}"
  spec {
    rules {
      values {
        allowed_values = concat(["in:me-central2-locations"], sort(values(var.approved_transfer_location_values)))







      }



    }

  }
  depends_on = [terraform_data.production_boundary]
}

resource "google_dns_managed_zone" "private" {
  project    = var.project_id
  name       = var.private_zone_name
  dns_name   = var.private_dns_suffix
  visibility = "private"
  private_visibility_config {
    networks { network_url = var.network_id }
  }
}

resource "google_dns_record_set" "private" {
  for_each     = var.private_addresses
  project      = var.project_id
  managed_zone = google_dns_managed_zone.private.name
  name         = "${each.key}.${var.private_dns_suffix}"
  type         = "A"
  ttl          = 60
  rrdatas      = [each.value]
}

data "google_dns_managed_zone" "public" {
  project = var.project_id
  name    = var.public_zone_name
}

resource "google_dns_record_set" "public" {
  for_each     = var.public_addresses
  project      = var.project_id
  managed_zone = data.google_dns_managed_zone.public.name
  name         = "${each.key}.${var.public_dns_suffix}"
  type         = "A"
  ttl          = 300
  rrdatas      = [each.value]
}





