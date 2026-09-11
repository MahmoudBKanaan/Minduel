mock_provider "google" {}
variables {
  project_id                 = "minduel-staging-001"
  name                       = "minduel-staging-postgres"
  private_network_id         = "projects/example/global/networks/minduel"
  private_service_connection = "servicenetworking-googleapis-com"
  kms_key_name               = "projects/example/locations/me-central2/keyRings/data/cryptoKeys/postgres"
}
run "private_ha_pitr_postgres_18" {
  command = plan
  assert {
    condition     = google_sql_database_instance.this.database_version == "POSTGRES_18"
    error_message = "PostgreSQL 18 required."















  }
  assert {
    condition     = google_sql_database_instance.this.settings[0].availability_type == "REGIONAL"
    error_message = "Regional HA required."















  }
  assert {
    condition     = google_sql_database_instance.this.settings[0].ip_configuration[0].ipv4_enabled == false
    error_message = "Public IPv4 forbidden."















  }
  assert {
    condition     = google_sql_database_instance.this.settings[0].backup_configuration[0].point_in_time_recovery_enabled
    error_message = "PITR required."















  }
  assert {
    condition     = google_sql_database_instance.this.settings[0].backup_configuration[0].enabled
    error_message = "Automated encrypted backups required."
  }
  assert {
    condition     = google_sql_database_instance.this.settings[0].backup_configuration[0].backup_retention_settings[0].retained_backups == 35
    error_message = "Exactly 35 rolling database backups are required."
  }
  assert {
    condition     = google_sql_database_instance.this.settings[0].backup_configuration[0].transaction_log_retention_days >= 7
    error_message = "PITR transaction logs must be retained."
  }
  assert {
    condition     = google_sql_database_instance.this.deletion_protection
    error_message = "Deletion protection required."















  }
  assert {
    condition     = google_sql_database_instance.this.encryption_key_name != null
    error_message = "CMEK required."















  }
  assert {
    condition     = length(google_monitoring_alert_policy.capacity) == 3
    error_message = "Capacity monitoring incomplete."















  }
}





