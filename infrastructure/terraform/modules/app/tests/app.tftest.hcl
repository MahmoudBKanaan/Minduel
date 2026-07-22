mock_provider "google" {}

variables {
  project_id                             = "minduel-staging-001"
  name                                   = "minduel-staging-app"
  region                                 = "me-central2"
  zones                                  = ["me-central2-a", "me-central2-b"]
  subnetwork_id                          = "projects/example/regions/me-central2/subnetworks/application"
  source_image                           = "projects/cos-cloud/global/images/cos-immutable-123"
  boot_disk_kms_key                      = "projects/example/locations/me-central2/keyRings/runtime/cryptoKeys/boot"
  container_image                        = "me-central2-docker.pkg.dev/example/runtime/backend@sha256:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
  signature_verifier_image               = "gcr.io/projectsigstore/cosign@sha256:bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
  container_signing_public_key_secret_id = "container-signing-public-key"
  artifact_registry_host                 = "me-central2-docker.pkg.dev"
  autoscaling_enabled                    = true
  capacity_evidence_id                   = "CAP-1997"
}

run "private_multi_zone_application_plan" {
  command = plan
  assert {
    condition     = length(google_compute_region_instance_group_manager.this.distribution_policy_zones) >= 2
    error_message = "Application MIG must span two or more zones."

  }
  assert {
    condition     = length(google_compute_instance_template.this.network_interface[0].access_config) == 0
    error_message = "Application instances must not receive public IP addresses."

  }
  assert {
    condition     = google_compute_instance_template.this.shielded_instance_config[0].enable_secure_boot
    error_message = "Secure Boot is mandatory."

  }
  assert {
    condition     = google_compute_region_instance_group_manager.this.update_policy[0].max_unavailable_fixed == 0
    error_message = "Rolling replacement must keep all required replicas available."

  }
  assert {
    condition     = google_compute_region_autoscaler.this[0].autoscaling_policy[0].min_replicas >= 2
    error_message = "Autoscaling minimum must preserve high availability."

  }
  assert {
    condition     = can(regex("@sha256:[a-f0-9]{64}", google_compute_instance_template.this.metadata_startup_script))
    error_message = "Startup must use a digest-pinned container."

  }
  assert {
    condition     = strcontains(google_compute_instance_template.this.metadata_startup_script, "--user 65532:65532") && strcontains(google_compute_instance_template.this.metadata_startup_script, "--cap-drop=ALL")
    error_message = "Runtime must be non-root and capability-free."

  }
  assert {
    condition     = strcontains(google_compute_instance_template.this.metadata_startup_script, "verify --key")
    error_message = "Container signature verification is required."

  }
}

run "rejects_single_zone" {
  command = plan
  variables {
    zones = ["me-central2-a"]
  }
  expect_failures = [var.zones]
}

run "rejects_secret_like_environment" {
  command = plan
  variables {
    runtime_environment = { DATABASE_PASSWORD = "forbidden" }
  }
  expect_failures = [terraform_data.validation]
}





