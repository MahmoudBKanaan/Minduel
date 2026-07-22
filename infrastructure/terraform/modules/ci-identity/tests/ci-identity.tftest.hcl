mock_provider "google" {}

variables {
  project_id                 = "minduel-staging-001"
  github_repository          = "minduel-org/minduel"
  github_repository_id       = "123456789"
  github_repository_owner_id = "987654321"
  allowed_refs               = ["refs/heads/main", "refs/tags/release-v1"]
  service_account_roles      = ["roles/artifactregistry.writer"]
}

run "keyless_repository_bound_federation" {
  command = plan

  assert {
    condition     = google_iam_workload_identity_pool_provider.github.oidc[0].issuer_uri == "https://token.actions.githubusercontent.com"
    error_message = "Only the official GitHub Actions issuer is allowed."















  }
  assert {
    condition     = strcontains(google_iam_workload_identity_pool_provider.github.attribute_condition, "repository_id == '123456789'")
    error_message = "Immutable repository ID restriction is required."















  }
  assert {
    condition     = strcontains(google_iam_workload_identity_pool_provider.github.attribute_condition, "repository_owner_id == '987654321'")
    error_message = "Immutable repository-owner ID restriction is required."















  }
  assert {
    condition     = strcontains(google_iam_workload_identity_pool_provider.github.attribute_condition, "refs/heads/main")
    error_message = "Exact protected-ref restriction is required."















  }
  assert {
    condition     = google_service_account_iam_member.github.role == "roles/iam.workloadIdentityUser"
    error_message = "GitHub principal may only impersonate through Workload Identity Federation."















  }
  assert {
    condition     = length(google_project_iam_member.ci) == 1
    error_message = "Only explicitly requested CI roles may be granted."















  }
}





