output "log_bucket_id" {
  value = google_logging_project_bucket_config.regional.id
}
output "telemetry_bucket_names" {
  value = { for kind, bucket in google_storage_bucket.telemetry : kind => bucket.name }
}
output "dashboard_ids" {
  value = { for name, dashboard in google_monitoring_dashboard.domain : name => dashboard.id }
}
output "notification_channel_ids" {
  value = { for name, channel in google_monitoring_notification_channel.this : name => channel.id }
}





