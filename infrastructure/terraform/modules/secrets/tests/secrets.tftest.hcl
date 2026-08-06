mock_provider "google" {}

variables {
  project_id   = "minduel-staging-001"
  kms_key_name = "projects/example/locations/me-central2/keyRings/data/cryptoKeys/data"
  secrets = {
    jwt-signing-config = {
      rotation_period     = "7776000s"
      next_rotation_time  = "2026-10-20T00:00:00Z"
      rotation_topic      = "projects/minduel-staging-001/topics/secret-rotation"
      version_destroy_ttl = "604800s"















    }
    redis-auth = {}















  }
  workload_access = {
    identity_jwt = {
      secret_id = "jwt-signing-config"
      member    = "serviceAccount:identity@example.iam.gserviceaccount.com"















    }
    redis_runtime = {
      secret_id = "redis-auth"
      member    = "serviceAccount:redis@example.iam.gserviceaccount.com"















    }















  }
}

run "regional_cmek_metadata_only_access" {
  command = plan

  assert {
    condition     = length(google_secret_manager_secret.this) == 2
    error_message = "Every declared secret entry must be managed."















  }
  assert {
    condition     = alltrue([for secret in google_secret_manager_secret.this : secret.replication[0].user_managed[0].replicas[0].location == "me-central2"])
    error_message = "Secrets must remain in the approved region."















  }
  assert {
    condition     = alltrue([for secret in google_secret_manager_secret.this : secret.replication[0].user_managed[0].replicas[0].customer_managed_encryption[0].kms_key_name != null])
    error_message = "Every secret requires CMEK."















  }
  assert {
    condition     = alltrue([for grant in google_secret_manager_secret_iam_member.workload : grant.role == "roles/secretmanager.secretAccessor"])
    error_message = "Workloads may receive only per-secret accessor rights."















  }
}





