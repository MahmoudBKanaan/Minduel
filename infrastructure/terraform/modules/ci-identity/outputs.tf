output "workload_identity_provider" {
  value = google_iam_workload_identity_pool_provider.github.name
}
output "service_account_email" {
  value = google_service_account.ci.email
}
output "github_actions_audience" {
  value = "//iam.googleapis.com/${google_iam_workload_identity_pool_provider.github.name}"
}
output "principal_set" {
  value = google_service_account_iam_member.github.member
}





