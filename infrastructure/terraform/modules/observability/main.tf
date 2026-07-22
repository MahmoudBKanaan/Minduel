locals {
  storage = {
    metrics = var.metrics_retention_days
    traces  = var.traces_retention_days

  }
  dashboards = toset([
    "application", "matchmaking", "battle-integrity", "peer-scoring", "progression",
    "media", "safety", "privacy", "business-cost",
  ])
  labels = merge(var.labels, { application = "minduel", managed_by = "terraform" })
}

resource "terraform_data" "validation" {
  lifecycle {
    precondition {
      condition     = var.log_retention_days >= 30 && var.metrics_retention_days >= 30 && var.traces_retention_days >= 7
      error_message = "Telemetry retention is below the controlled operational baseline."



    }

  }
}

resource "google_logging_project_bucket_config" "regional" {
  project        = var.project_id
  location       = var.region
  bucket_id      = "${var.name_prefix}-logs"
  retention_days = var.log_retention_days
  cmek_settings {
    kms_key_name = var.kms_key_name
  }
  lifecycle {
    prevent_destroy = true
  }
}

resource "google_logging_project_sink" "regional" {
  project                = var.project_id
  name                   = "${var.name_prefix}-regional-logs"
  destination            = "logging.googleapis.com/${google_logging_project_bucket_config.regional.id}"
  filter                 = "NOT jsonPayload.audio:* AND NOT jsonPayload.access_token:* AND NOT jsonPayload.refresh_token:* AND NOT jsonPayload.assessment_answers:*"
  unique_writer_identity = true
}

resource "google_storage_bucket" "telemetry" {
  for_each                    = local.storage
  project                     = var.project_id
  name                        = "${var.project_id}-${var.name_prefix}-${each.key}"
  location                    = var.region
  storage_class               = "REGIONAL"
  uniform_bucket_level_access = true
  public_access_prevention    = "enforced"
  labels                      = merge(local.labels, { telemetry_type = each.key })
  encryption {
    default_kms_key_name = var.kms_key_name
  }
  versioning {
    enabled = true
  }
  lifecycle_rule {
    condition {
      age = each.value
    }
    action {
      type = "Delete"
    }

  }
  lifecycle {
    prevent_destroy = true
  }
  depends_on = [terraform_data.validation]
}

resource "google_monitoring_notification_channel" "this" {
  for_each     = var.notification_channels
  project      = var.project_id
  display_name = each.value.display_name
  type         = each.value.type
  labels       = each.value.labels
  enabled      = true
}

resource "google_monitoring_dashboard" "domain" {
  for_each = local.dashboards
  project  = var.project_id
  dashboard_json = jsonencode({
    displayName = "Minduel ${replace(title(each.key), "-", " ")}"
    labels = { application = "minduel", managed_by = "terraform"



    }
    mosaicLayout = {
      columns = 12
      tiles = [{
        xPos = 0, yPos = 0, width = 12, height = 4
        widget = {
          title = "${each.key} request and error signals"
          xyChart = {
            dataSets = [{
              plotType   = "LINE"
              targetAxis = "Y1"
              timeSeriesQuery = { timeSeriesFilter = {
                filter = "metric.type=\"logging.googleapis.com/user/minduel_${replace(each.key, "-", "_")}_events\""
                aggregation = { alignmentPeriod = "60s", perSeriesAligner = "ALIGN_RATE"







                }

                }







              }
            }]
            yAxis = { label = "events/s", scale = "LINEAR"







            }















          }















        }
      }]



    }
  })
}





