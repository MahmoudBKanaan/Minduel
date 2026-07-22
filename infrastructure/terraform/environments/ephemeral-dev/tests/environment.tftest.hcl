mock_provider "google" {}
variables {
  project_id        = "minduel-dev-001"
  run_id            = "12345-1"
  source_image      = "projects/cos-cloud/global/images/cos-immutable-1"
  boot_disk_kms_key = "projects/example/locations/me-central2/keyRings/ci/cryptoKeys/ephemeral"
  test_image        = "me-central2-docker.pkg.dev/example/test/app@sha256:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
  smoke_source_cidr = "203.0.113.10/32"
}
run "ephemeral_signed_smoke_target" {
  command = plan
  assert {
    condition     = can(regex("@sha256:[a-f0-9]{64}", google_compute_instance.test.metadata_startup_script))
    error_message = "Test image must be digest pinned."















  }
  assert {
    condition     = google_compute_firewall.smoke.source_ranges == ["203.0.113.10/32"]
    error_message = "Smoke port must be runner-restricted."















  }
  assert {
    condition     = google_compute_instance.test.boot_disk[0].kms_key_self_link != null
    error_message = "Ephemeral boot disk must use CMEK."















  }
}






