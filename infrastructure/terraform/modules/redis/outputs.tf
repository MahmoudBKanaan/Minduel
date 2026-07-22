output "tls_endpoints" {
  value = [for key in sort(keys(google_compute_address.node)) : "rediss://${google_compute_address.node[key].address}:6379"]
}
output "primary_endpoint" {
  value = "rediss://${google_compute_address.node["0"].address}:6379"
}
output "sentinel_endpoints" {
  value = [for key in sort(keys(google_compute_address.node)) : "rediss://${google_compute_address.node[key].address}:26379"]
}
output "service_account_email" {
  value = google_service_account.runtime.email
}
output "monitoring_policy_ids" {
  value = { for key, policy in google_monitoring_alert_policy.node_down : key => policy.id }
}





