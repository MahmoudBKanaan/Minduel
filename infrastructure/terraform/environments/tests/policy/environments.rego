package minduel.terraform.environments
import rego.v1
deny contains "production outside Dammam" if {
  input.environment == "production"
  input.region != "me-central2"
}
deny contains "production credentials shared" if {
  input.environment != "production"
  contains(lower(input.deployment_service_account), "prod")
}
deny contains "unexpected public DNS name" if {
  name := input.public_names[_]
  not name in {"api", "media", "admin"}
}
