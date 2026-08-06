output "ip_address" {
  value = google_compute_address.edge.address
}
output "dns_name" {
  value = google_dns_record_set.application.name
}
output "dns_name_servers" {
  value = google_dns_managed_zone.public.name_servers
}
output "certificate_id" {
  value = google_certificate_manager_certificate.this.id
}
output "backend_service_id" {
  value = google_compute_region_backend_service.backend.id
}
output "cloud_armor_policy_id" {
  value = google_compute_region_security_policy.this.id
}
output "https_forwarding_rule_id" {
  value = google_compute_forwarding_rule.https.id
}
output "tls_policy_id" {
  value = google_compute_region_ssl_policy.https.id
}





