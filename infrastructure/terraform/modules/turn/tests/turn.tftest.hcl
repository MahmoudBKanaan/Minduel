mock_provider "google" {}
variables {
  project_id                = "minduel-staging-001"
  name                      = "minduel-staging"
  zones                     = ["me-central2-a", "me-central2-b"]
  network_id                = "projects/example/global/networks/minduel"
  subnetwork_id             = "projects/example/regions/me-central2/subnetworks/media"
  source_image              = "projects/cos-cloud/global/images/cos-125-1"
  container_image           = "coturn/coturn:4.17.0-r0@sha256:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
  boot_disk_kms_key         = "projects/example/locations/me-central2/keyRings/media/cryptoKeys/turn"
  auth_secret_id            = "turn-auth"
  tls_certificate_secret_id = "turn-cert"
  tls_private_key_secret_id = "turn-key"
  realm                     = "turn.minduel.example"
}
run "static_udp_tls_quota_paths" {
  command = plan
  assert {
    condition     = google_compute_forwarding_rule.udp_listener.ip_protocol == "UDP"
    error_message = "TURN UDP listener required."















  }
  assert {
    condition     = google_compute_forwarding_rule.tls.ip_protocol == "TCP"
    error_message = "TURN TLS listener required."















  }
  assert {
    condition     = strcontains(google_compute_instance_template.turn.metadata_startup_script, "user-quota=12")
    error_message = "Per-user quota required."















  }
  assert {
    condition     = strcontains(google_compute_instance_template.turn.metadata_startup_script, "no-tlsv1")
    error_message = "Legacy TLS must be disabled."















  }
  assert {
    condition     = google_compute_health_check.turn.tcp_health_check[0].port == 3478
    error_message = "TURN health check required."















  }
}






