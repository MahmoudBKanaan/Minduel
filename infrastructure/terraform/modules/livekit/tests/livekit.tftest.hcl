mock_provider "google" {}
variables {
  project_id             = "minduel-staging-001"
  name                   = "minduel-staging"
  zones                  = ["me-central2-a", "me-central2-b"]
  network_id             = "projects/example/global/networks/minduel"
  subnetwork_id          = "projects/example/regions/me-central2/subnetworks/media"
  source_image           = "projects/cos-cloud/global/images/cos-125-1"
  container_image        = "livekit/livekit-server:v1.12.0@sha256:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
  boot_disk_kms_key      = "projects/example/locations/me-central2/keyRings/media/cryptoKeys/livekit"
  redis_tls_endpoint     = "redis.internal:6379"
  redis_auth_secret_id   = "redis-auth"
  redis_ca_secret_id     = "redis-ca"
  livekit_keys_secret_id = "livekit-keys"
}
run "regional_private_redis_media_paths" {
  command = plan
  assert {
    condition     = google_compute_region_instance_group_manager.livekit.target_size >= 2
    error_message = "At least two LiveKit nodes required."















  }
  assert {
    condition     = google_compute_forwarding_rule.udp.ip_protocol == "UDP"
    error_message = "UDP media path required."















  }
  assert {
    condition     = google_compute_forwarding_rule.tcp.ip_protocol == "TCP"
    error_message = "TCP fallback path required."















  }
  assert {
    condition     = strcontains(google_compute_instance_template.livekit.metadata_startup_script, "use_tls: true")
    error_message = "Private Redis TLS required."















  }
  assert {
    condition     = !strcontains(google_compute_instance_template.livekit.metadata_startup_script, "egress:")
    error_message = "Recording/egress must remain absent."















  }
}






