mock_provider "google" {}
variables {
  project_id                 = "minduel-dev-001"
  deployment_service_account = "minduel-dev-deploy@example.iam.gserviceaccount.com"
}
run "isolated_dev" {
  command = plan
  assert {
    condition     = output.environment == "dev"
    error_message = "Development root identity changed."















  }
}






