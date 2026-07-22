config {
  call_module_type = "all"
  }
plugin "google" {
  enabled = true
  version = "0.34.0"
  source  = "github.com/terraform-linters/tflint-ruleset-google"
}
rule "terraform_required_version" {
  enabled = true
  }
rule "terraform_required_providers" {
  enabled = true
  }





