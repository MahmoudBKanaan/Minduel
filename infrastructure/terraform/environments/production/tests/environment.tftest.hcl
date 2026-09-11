mock_provider "google" {}
variables {
  project_id                 = "minduel-production-001"
  deployment_service_account = "minduel-production-deploy@example.iam.gserviceaccount.com"
  github_repository          = "example/minduel"
  github_repository_id       = "123456789"
  github_repository_owner_id = "987654321"
  network_id                 = "projects/example/global/networks/minduel"
  public_zone_name           = "minduel-public"
  public_dns_suffix          = "minduel.example."
  private_addresses = { database = "10.1.0.2", redis = "10.1.0.3", observability = "10.1.0.4", services = "10.1.0.5"







  }
  public_addresses = { api = "203.0.113.10", media = "203.0.113.11", admin = "203.0.113.12"







  }
  dammam_commercial_gate = {
    status                        = "READY"
    commercial_access_evidence    = "EXT-2001"
    legal_transfer_evidence       = "EXT-2002"
    service_availability_evidence = "EXT-2003"















  }
}
run "dammam_isolated_dns_boundary" {
  command = plan
  assert {
    condition     = output.region == "me-central2"
    error_message = "Production region must remain Dammam."















  }
  assert {
    condition     = length(output.application_zones) >= 2 && length(output.livekit_zones) >= 2 && length(output.turn_zones) >= 2
    error_message = "Application and media planes require at least two zones."















  }
  assert {
    condition     = length(google_dns_record_set.private) == 4
    error_message = "All internal service classes require private DNS."















  }
  assert {
    condition     = length(google_dns_record_set.public) == 3
    error_message = "Only API, media and admin origins may be public."















  }
  assert {
    condition     = google_dns_managed_zone.private.visibility == "private"
    error_message = "Internal DNS zone must be private."















  }
  assert {
    condition     = alltrue([for capacity in values(output.autoscaling_capacity) : capacity.enabled == false])
    error_message = "Initial production autoscaling placeholders must remain disabled."















  }
}






