output "instance_group" {
  value = google_compute_region_instance_group_manager.this.instance_group
}
output "instance_group_manager_id" {
  value = google_compute_region_instance_group_manager.this.id
}
output "service_account_email" {
  value = google_service_account.runtime.email
}
output "health_check_id" {
  value = google_compute_health_check.autohealing.id
}
output "origin_target_tag" {
  value = "minduel-admin-origin"
}
output "proxy_firewall_rule_id" {
  value = google_compute_firewall.proxy_only.id
}





