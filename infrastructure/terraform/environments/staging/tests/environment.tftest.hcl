mock_provider "google" {}
variables {
  project_id                             = "minduel-staging-001"
  deployment_service_account             = "minduel-staging-deploy@example.iam.gserviceaccount.com"
  zones                                  = ["me-central2-a", "me-central2-b"]
  app_subnetwork_id                      = "projects/example/regions/me-central2/subnetworks/application"
  admin_network_id                       = "projects/example/global/networks/minduel"
  admin_subnetwork_id                    = "projects/example/regions/me-central2/subnetworks/admin"
  admin_proxy_only_subnet_cidr           = "10.10.0.0/23"
  source_image                           = "projects/cos-cloud/global/images/cos-immutable-123"
  boot_disk_kms_key                      = "projects/example/locations/me-central2/keyRings/runtime/cryptoKeys/boot"
  artifact_registry_host                 = "me-central2-docker.pkg.dev"
  backend_image                          = "me-central2-docker.pkg.dev/example/runtime/backend@sha256:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
  admin_image                            = "me-central2-docker.pkg.dev/example/runtime/admin@sha256:bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
  signature_verifier_image               = "gcr.io/projectsigstore/cosign@sha256:cccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccc"
  container_signing_public_key_secret_id = "container-signing-public-key"
}
run "isolated_staging" {
  command = plan
  assert {
    condition     = output.environment == "staging"
    error_message = "Staging root identity changed."















  }
}






