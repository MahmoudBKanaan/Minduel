package minduel.terraform.environments
import rego.v1
test_production_boundary if {
  violations := deny with input as {"environment": "production", "region": "me-central2", "deployment_service_account": "prod-deploy", "public_names": ["api", "media", "admin"]}
  count(violations) == 0
}
test_shared_prod_credential_denied if {
  violations := deny with input as {"environment": "dev", "region": "me-central2", "deployment_service_account": "prod-deploy", "public_names": []}
  "production credentials shared" in violations
}
