package minduel.terraform.livekit
import rego.v1
test_private_immutable if {
  result := deny with input as {"resource_changes": [{"type": "google_compute_instance_template", "change": {"after": {"network_interface": [{"access_config": []}], "metadata_startup_script": "image@sha256:abc"}}}]}
  count(result) == 0}
