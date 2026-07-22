mock_provider "google" {}
variables {
  project_id           = "minduel-production-001"
  restore_project_id   = "minduel-restore-001"
  restore_project_name = "Minduel isolated restore"
  billing_account_id   = "000000-000000-000000"
  folder_id            = "123456789"
  kms_key_name         = "projects/example/locations/me-central2/keyRings/backups/cryptoKeys/backups"
  pitr_enabled         = true
  snapshot_disks = {
    redis_data = { disk = "minduel-redis-data", zone = "me-central2-a"







    }















  }
  backup_writers    = ["serviceAccount:backup@example.iam.gserviceaccount.com"]
  restore_operators = ["group:restore@example.invalid"]
}
run "isolated_immutable_recovery" {
  command = plan
  assert {
    condition     = google_compute_resource_policy.daily_snapshots.snapshot_schedule_policy[0].retention_policy[0].max_retention_days >= 35
    error_message = "Snapshot retention baseline required."















  }
  assert {
    condition     = google_project.restore.auto_create_network == false
    error_message = "Restore project must not create a default network."















  }
  assert {
    condition     = google_storage_bucket.vault.public_access_prevention == "enforced"
    error_message = "Backup vault must prohibit public access."















  }
  assert {
    condition     = google_storage_bucket.vault.retention_policy[0].is_locked
    error_message = "Backup vault retention must be locked."















  }
  assert {
    condition     = google_storage_bucket_iam_member.writer["serviceAccount:backup@example.iam.gserviceaccount.com"].role == "roles/storage.objectCreator"
    error_message = "Backup writers must not receive delete rights."















  }
}






