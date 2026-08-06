package minduel.terraform.app

import rego.v1

test_secure_app_plan_has_no_denials if {
  result := deny with input as {"resource_changes": [
    {"type": "google_compute_instance_template", "change": {"after": {
      "network_interface": [{"access_config": []}],
      "shielded_instance_config": [{"enable_secure_boot": true}],
      "metadata_startup_script": "verify --key /keys/key image@sha256:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa --user 65532:65532 --read-only --cap-drop=ALL"
    }}},
    {"type": "google_compute_region_autoscaler", "change": {"after": {"autoscaling_policy": [{"min_replicas": 2}]}}}
  ]}
  count(result) == 0}
