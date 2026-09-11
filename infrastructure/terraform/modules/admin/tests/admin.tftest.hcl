mock_provider "google" {}

variables {
  project_id             = "minduel-staging-001"
  name                   = "minduel-staging-admin"
  region                 = "me-central2"
  zones                  = ["me-central2-a", "me-central2-b"]
  network_id             = "projects/example/global/networks/minduel"
  subnetwork_id          = "projects/example/regions/me-central2/subnetworks/admin"
  proxy_only_subnet_cidr = "10.10.0.0/23"
  source_image           = "projects/cos-cloud/global/images/cos-immutable-123"
  boot_disk_kms_key      = "projects/example/locations/me-central2/keyRings/runtime/cryptoKeys/boot"
  container_image        = "me-central2-docker.pkg.dev/example/runtime/admin@sha256:bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
  artifact_registry_host = "me-central2-docker.pkg.dev"
}

run "isolated_administration_origin" {
  command = plan
  assert {
    condition     = length(google_compute_instance_template.this.network_interface[0].access_config) == 0
    error_message = "Administration origin must have no public IP."















  }
  assert {
    condition     = length(google_compute_instance_template.this.service_account) == 1 && google_service_account.runtime.account_id == "minduel-staging-admin-runtime"
    error_message = "Administration origin requires its separate service identity."















  }
  assert {
    condition     = toset(google_compute_firewall.proxy_only.source_ranges) == toset(["10.10.0.0/23"])
    error_message = "Origin ingress must be restricted to the proxy-only subnet."















  }
  assert {
    condition     = toset(google_compute_firewall.proxy_only.target_tags) == toset(["minduel-admin-origin"])
    error_message = "Admin ingress must target only the administration origin."















  }
  assert {
    condition     = length(google_compute_region_instance_group_manager.this.distribution_policy_zones) >= 2
    error_message = "Administration origin must span at least two zones."















  }
}





