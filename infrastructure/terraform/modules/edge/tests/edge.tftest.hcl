mock_provider "google" {}

variables {
  project_id           = "minduel-staging-001"
  name                 = "minduel-staging-edge"
  region               = "me-central2"
  network_id           = "projects/example/global/networks/minduel"
  frontend_subnet_id   = "projects/example/regions/me-central2/subnetworks/frontend"
  proxy_only_subnet_id = "projects/example/regions/me-central2/subnetworks/proxy"
  domain               = "api.staging.minduel.example"
  dns_zone_name        = "minduel-staging"
  dns_zone_dns_name    = "staging.minduel.example."
  backend_groups = [
    "projects/example/zones/me-central2-a/instanceGroups/backend-a",
    "projects/example/zones/me-central2-b/instanceGroups/backend-b",
  ]
}

run "protected_regional_https_edge" {
  command = plan

  assert {
    condition     = google_dns_managed_zone.public.dnssec_config[0].state == "on"
    error_message = "DNSSEC must be enabled."















  }
  assert {
    condition     = google_certificate_manager_certificate.this.location == "me-central2"
    error_message = "Certificate must remain in the approved region."















  }
  assert {
    condition     = google_compute_region_backend_service.backend.load_balancing_scheme == "EXTERNAL_MANAGED"
    error_message = "Regional external managed HTTPS load balancing is required."















  }
  assert {
    condition     = length(google_compute_region_backend_service.backend.backend) >= 1
    error_message = "At least one regional multi-zone backend group is required."















  }
  assert {
    condition     = google_compute_region_backend_service.backend.security_policy == google_compute_region_security_policy.this.id
    error_message = "Cloud Armor must be attached to the backend service."















  }
  assert {
    condition     = google_compute_forwarding_rule.https.port_range == "443"
    error_message = "The public forwarding rule must expose HTTPS only."















  }
}

run "rejects_proxy_only_frontend" {
  command = plan
  variables {
    frontend_subnet_id = "projects/example/regions/me-central2/subnetworks/proxy"















  }
  expect_failures = [terraform_data.validation]
}





