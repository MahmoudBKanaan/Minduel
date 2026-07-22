locals {
  labels = merge(var.labels, { application = "minduel", data_classification = "restricted", managed_by = "terraform" })
}

resource "terraform_data" "policy" {
  input = {
    pitr_enabled                        = var.pitr_enabled
    pitr_transaction_log_retention_days = var.pitr_transaction_log_retention_days

  }
  lifecycle {
    precondition {
      condition     = var.pitr_enabled && var.pitr_transaction_log_retention_days >= 7
      error_message = "The PostgreSQL module must provide enabled PITR with at least seven days of transaction logs."



    }
    precondition {
      condition     = var.snapshot_retention_days >= 35 && var.vault_retention_days >= 90
      error_message = "Backup retention is below the controlled recovery baseline."



    }
    precondition {
      condition     = alltrue([for member in setunion(var.backup_writers, var.restore_operators) : can(regex("^(serviceAccount|group):", member))])
      error_message = "Backup access is limited to workload identities and controlled groups."



    }

  }
}

resource "google_compute_resource_policy" "daily_snapshots" {
  project = var.project_id
  name    = "minduel-daily-snapshots"
  region  = var.region
  snapshot_schedule_policy {
    schedule {
      daily_schedule {
        days_in_cycle = 1
        start_time    = var.snapshot_start_time







      }



    }
    retention_policy {
      max_retention_days    = var.snapshot_retention_days
      on_source_disk_delete = "KEEP_AUTO_SNAPSHOTS"



    }
    snapshot_properties {
      guest_flush       = true
      storage_locations = [var.region]
      labels            = local.labels



    }

  }
  depends_on = [terraform_data.policy]
}

resource "google_compute_disk_resource_policy_attachment" "snapshot" {
  for_each = var.snapshot_disks
  project  = var.project_id
  name     = google_compute_resource_policy.daily_snapshots.name
  disk     = each.value.disk
  zone     = each.value.zone
}

resource "google_project" "restore" {
  project_id          = var.restore_project_id
  name                = var.restore_project_name
  billing_account     = var.billing_account_id
  folder_id           = var.folder_id
  auto_create_network = false
  deletion_policy     = "PREVENT"
  labels              = merge(local.labels, { purpose = "isolated-restore" })
}

resource "google_project_service" "restore" {
  for_each           = toset(["compute.googleapis.com", "storage.googleapis.com", "logging.googleapis.com", "monitoring.googleapis.com", "cloudkms.googleapis.com"])
  project            = google_project.restore.project_id
  service            = each.value
  disable_on_destroy = false
}

data "google_storage_project_service_account" "restore" {
  project    = google_project.restore.project_id
  depends_on = [google_project_service.restore]
}

resource "google_kms_crypto_key_iam_member" "restore_storage" {
  crypto_key_id = var.kms_key_name
  role          = "roles/cloudkms.cryptoKeyEncrypterDecrypter"
  member        = "serviceAccount:${data.google_storage_project_service_account.restore.email_address}"
}

resource "google_storage_bucket" "vault" {
  project                     = google_project.restore.project_id
  name                        = "${var.restore_project_id}-minduel-backup-vault"
  location                    = var.region
  storage_class               = "REGIONAL"
  uniform_bucket_level_access = true
  public_access_prevention    = "enforced"
  labels                      = local.labels
  encryption {
    default_kms_key_name = var.kms_key_name
  }
  versioning {
    enabled = true
  }
  retention_policy {
    retention_period = var.vault_retention_days * 86400
    is_locked        = true

  }
  lifecycle {
    prevent_destroy = true
  }
  depends_on = [google_project_service.restore, google_kms_crypto_key_iam_member.restore_storage]
}

resource "google_storage_bucket_iam_member" "writer" {
  for_each = var.backup_writers
  bucket   = google_storage_bucket.vault.name
  role     = "roles/storage.objectCreator"
  member   = each.value
}
resource "google_storage_bucket_iam_member" "restorer" {
  for_each = var.restore_operators
  bucket   = google_storage_bucket.vault.name
  role     = "roles/storage.objectViewer"
  member   = each.value
}
resource "google_project_iam_member" "restore_operator" {
  for_each = var.restore_operators
  project  = google_project.restore.project_id
  role     = "roles/compute.storageAdmin"
  member   = each.value
}





