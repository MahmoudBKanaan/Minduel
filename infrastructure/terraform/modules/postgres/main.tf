locals {
  labels = merge(var.labels, {
    application         = "minduel"
    component           = "postgresql"
    data_classification = "restricted"
    managed_by          = "terraform"
  })
  alerts = {
    cpu = {
      metric    = "cloudsql.googleapis.com/database/cpu/utilization"
      threshold = 0.8
      aligner   = "ALIGN_MEAN"



    }
    memory = {
      metric    = "cloudsql.googleapis.com/database/memory/utilization"
      threshold = 0.85
      aligner   = "ALIGN_MEAN"



    }
    disk = {
      metric    = "cloudsql.googleapis.com/database/disk/utilization"
      threshold = 0.8
      aligner   = "ALIGN_MEAN"



    }

  }
}

resource "terraform_data" "private_service_dependency" {
  input = var.private_service_connection
  lifecycle {
    precondition {
      condition     = var.disk_autoresize_limit_gb > var.disk_size_gb
      error_message = "Disk autoresize limit must exceed initial disk size."



    }
    precondition {
      condition = (
        var.backup_retention_count == 35
        && var.transaction_log_retention_days >= 7
        && var.transaction_log_archive_interval_minutes <= 15
      )
      error_message = "Backups must roll for exactly 35 days and PITR log archiving must meet the 15-minute RPO."



    }

  }
}

resource "google_sql_database_instance" "this" {
  project             = var.project_id
  name                = var.name
  region              = var.region
  database_version    = "POSTGRES_18"
  encryption_key_name = var.kms_key_name
  deletion_protection = true

  settings {
    tier                        = var.tier
    edition                     = var.edition
    availability_type           = "REGIONAL"
    disk_type                   = "PD_SSD"
    disk_size                   = var.disk_size_gb
    disk_autoresize             = true
    disk_autoresize_limit       = var.disk_autoresize_limit_gb
    deletion_protection_enabled = true
    user_labels                 = local.labels

    backup_configuration {
      enabled                        = true
      point_in_time_recovery_enabled = true
      start_time                     = "00:00"
      transaction_log_retention_days = var.transaction_log_retention_days
      backup_retention_settings {
        retained_backups = var.backup_retention_count
        retention_unit   = "COUNT"







      }



    }

    ip_configuration {
      ipv4_enabled                                  = false
      private_network                               = var.private_network_id
      enable_private_path_for_google_cloud_services = true
      ssl_mode                                      = "ENCRYPTED_ONLY"



    }

    maintenance_window {
      day          = var.maintenance_day
      hour         = var.maintenance_hour_utc
      update_track = "stable"



    }

    database_flags {

      name  = "cloudsql.iam_authentication"
      value = "on"







    }
    database_flags {
      name  = "password_encryption"
      value = "scram-sha-256"







    }
    database_flags {
      name  = "log_connections"
      value = "on"







    }
    database_flags {
      name  = "log_disconnections"
      value = "on"







    }
    database_flags {
      name  = "log_min_duration_statement"
      value = "1000"







    }

    insights_config {
      query_insights_enabled  = false
      record_application_tags = false
      record_client_address   = false



    }

  }

  lifecycle {

    prevent_destroy = true

  }
  depends_on = [terraform_data.private_service_dependency]
}

resource "google_monitoring_alert_policy" "capacity" {
  for_each              = local.alerts
  project               = var.project_id
  display_name          = "Minduel PostgreSQL ${each.key} saturation"
  combiner              = "OR"
  enabled               = true
  severity              = "WARNING"
  notification_channels = var.notification_channels
  user_labels = {
    application = "minduel"
    component   = "postgresql"

  }

  conditions {
    display_name = "${each.key} above threshold"
    condition_threshold {
      filter          = "resource.type=\"cloudsql_database\" AND metric.type=\"${each.value.metric}\" AND resource.labels.database_id=\"${var.project_id}:${var.name}\""
      comparison      = "COMPARISON_GT"
      threshold_value = each.value.threshold
      duration        = "300s"
      aggregations {
        alignment_period   = "60s"
        per_series_aligner = each.value.aligner







      }
      evaluation_missing_data = "EVALUATION_MISSING_DATA_ACTIVE"



    }

  }

  documentation {
    content   = "Investigate PostgreSQL ${each.key} saturation. Follow the database capacity and failover runbook."
    mime_type = "text/markdown"

  }
}





