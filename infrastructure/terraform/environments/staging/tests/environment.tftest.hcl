mock_provider "google" {}
variables {
  project_id                 = "minduel-staging-001"
  deployment_service_account = "minduel-staging-deploy@example.iam.gserviceaccount.com"
}
run "isolated_staging" {
  command = plan
  assert {
    condition     = output.environment == "staging"
    error_message = "Staging root identity changed."















  }
}






