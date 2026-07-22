output "public_ip" {
  value = google_compute_address.media.address
}
output "api_endpoint" {
  value = "https://${google_compute_address.media.address}:7880"
}
output "instance_group" {
  value = google_compute_region_instance_group_manager.livekit.instance_group
}
output "service_account_email" {
  value = google_service_account.runtime.email
}





