package minduel.terraform.environments
import rego.v1
test_production_boundary if {
  count(deny with input as {"environment": "production", "region": "me-central2", "deployment_service_account": "prod-deploy", "public_names": ["api", "media", "admin"]}) == 0
}
test_shared_prod_credential_denied if {
  "production credentials shared" in deny with input as {"environment": "dev", "region": "me-central2", "deployment_service_account": "prod-deploy", "public_names": []}
}
