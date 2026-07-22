locals {
  allowed_refs_cel = jsonencode(sort(tolist(var.allowed_refs)))
  identity_condition = (
    var.require_protected_release_tag
    ? "assertion.repository == '${var.github_repository}' && assertion.repository_id == '${var.github_repository_id}' && assertion.repository_owner_id == '${var.github_repository_owner_id}' && assertion.ref.startsWith('refs/tags/v') && assertion.environment == '${var.protected_environment}'"
    : "assertion.repository == '${var.github_repository}' && assertion.repository_id == '${var.github_repository_id}' && assertion.repository_owner_id == '${var.github_repository_owner_id}' && assertion.ref in ${local.allowed_refs_cel}"
  )
}

resource "google_iam_workload_identity_pool" "github" {
  project                   = var.project_id
  workload_identity_pool_id = var.pool_id
  display_name              = "GitHub Actions"
  description               = "Short-lived GitHub Actions identities for Minduel CI/CD."
  disabled                  = false
}

resource "google_iam_workload_identity_pool_provider" "github" {
  project                            = var.project_id
  workload_identity_pool_id          = google_iam_workload_identity_pool.github.workload_identity_pool_id
  workload_identity_pool_provider_id = var.provider_id
  display_name                       = "Minduel GitHub Actions"
  description                        = "Restricted to one immutable repository/owner identity and exact protected refs."

  attribute_mapping = {
    "google.subject"                = "assertion.sub"
    "attribute.actor"               = "assertion.actor"
    "attribute.repository"          = "assertion.repository"
    "attribute.repository_id"       = "assertion.repository_id"
    "attribute.repository_owner_id" = "assertion.repository_owner_id"
    "attribute.ref"                 = "assertion.ref"















  }

  attribute_condition = local.identity_condition

  oidc {
    issuer_uri = "https://token.actions.githubusercontent.com"















  }
}

resource "google_service_account" "ci" {
  project      = var.project_id
  account_id   = var.service_account_id
  display_name = "Minduel GitHub Actions CI"
  description  = "Keyless CI identity; service-account key creation is not managed or permitted by this module."
}

resource "google_service_account_iam_member" "github" {
  service_account_id = google_service_account.ci.name
  role               = "roles/iam.workloadIdentityUser"
  member             = "principalSet://iam.googleapis.com/${google_iam_workload_identity_pool.github.name}/attribute.repository/${var.github_repository}"
  depends_on         = [google_iam_workload_identity_pool_provider.github]
}

resource "google_project_iam_member" "ci" {
  for_each = var.service_account_roles
  project  = var.project_id
  role     = each.value
  member   = "serviceAccount:${google_service_account.ci.email}"
}





