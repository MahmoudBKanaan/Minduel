mock_provider "google" {}
variables {
  project_id   = "minduel-staging-001"
  name_prefix  = "minduel-staging"
  kms_key_name = "projects/example/locations/me-central2/keyRings/logs/cryptoKeys/logs"
  notification_channels = {
    operations = { display_name = "Minduel operations", type = "email", labels = { email_address = "ops@example.invalid"
      }







    }















  }
}
run "regional_minimised_observability" {
  command = plan
  assert {
    condition     = google_logging_project_bucket_config.regional.location == "me-central2"
    error_message = "Logs must remain in the approved region."















  }
  assert {
    condition     = google_logging_project_bucket_config.regional.cmek_settings[0].kms_key_name != null
    error_message = "Logs require CMEK."















  }
  assert {
    condition     = alltrue([for bucket in google_storage_bucket.telemetry : bucket.public_access_prevention == "enforced" && bucket.uniform_bucket_level_access])
    error_message = "Telemetry archives must be private."















  }
  assert {
    condition     = length(google_monitoring_dashboard.domain) == 9
    error_message = "All KB dashboard domains are required."















  }
  assert {
    condition     = strcontains(google_logging_project_sink.regional.filter, "access_token")
    error_message = "Sensitive telemetry exclusion filter required."















  }
}






