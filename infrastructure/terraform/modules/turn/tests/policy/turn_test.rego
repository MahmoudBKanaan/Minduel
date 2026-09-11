package minduel.terraform.turn
import rego.v1
test_authenticated_bounded if {
  result := deny with input as {"resource_changes": [{"type": "google_compute_instance_template", "change": {"after": {"metadata_startup_script": "use-auth-secret\nuser-quota=12"}}}]}
  count(result) == 0
}
