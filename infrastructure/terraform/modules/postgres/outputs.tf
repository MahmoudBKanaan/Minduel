output "instance_id" {
  value = google_sql_database_instance.this.id
}
output "connection_name" {
  value = google_sql_database_instance.this.connection_name
}
output "private_ip_address" {
  value = google_sql_database_instance.this.private_ip_address
}
output "database_version" {
  value = google_sql_database_instance.this.database_version
}
output "monitoring_policy_ids" {
  value = { for key, policy in google_monitoring_alert_policy.capacity : key => policy.id }
}





