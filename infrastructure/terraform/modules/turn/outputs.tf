output "udp_public_ip" {
  value = google_compute_address.udp.address
}
output "tls_public_ip" {
  value = google_compute_address.tls.address
}
output "udp_uri" {
  value = "turn:${google_compute_address.udp.address}:3478?transport=udp"
}
output "tls_uri" {
  value = "turns:${google_compute_address.tls.address}:5349?transport=tcp"
}
output "health_check_id" {
  value = google_compute_health_check.turn.id
}





