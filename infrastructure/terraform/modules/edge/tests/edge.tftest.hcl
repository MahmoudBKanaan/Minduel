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

  override_resource {
    target          = google_compute_region_security_policy.this
    override_during = plan
    values = {
      id = "projects/minduel-staging-001/regions/me-central2/securityPolicies/minduel-staging-edge-armor"
    }
  }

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
    condition     = length(var.backend_groups) >= 1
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
  assert {
    condition     = google_compute_region_ssl_policy.https.min_tls_version == "TLS_1_2"
    error_message = "TLS older than 1.2 must be rejected."
  }
  assert {
    condition     = google_compute_region_ssl_policy.https.profile == "RESTRICTED"
    error_message = "The restricted managed TLS profile is required."
  }
  assert {
    condition     = google_compute_region_security_policy_rule.ip_rate_limit.action == "rate_based_ban"
    error_message = "The edge must enforce per-IP rate-based bans."
  }
  assert {
    condition     = google_compute_region_security_policy_rule.suspected_bot_rate_limit.action == "rate_based_ban"
    error_message = "Suspected bots must receive a stricter edge quota."
  }
}

run "rejects_proxy_only_frontend" {
  command = plan
  variables {
    frontend_subnet_id = "projects/example/regions/me-central2/subnetworks/proxy"















  }
  expect_failures = [terraform_data.validation]
}





