package minduel.terraform.admin

import rego.v1

test_private_admin_origin_has_no_denials if {
  result := deny with input as {"resource_changes": [{
    "type": "google_compute_instance_template",
    "change": {"after": {"network_interface": [{"access_config": []}], "tags": ["minduel-admin-origin"]}}
  }]}
  count(result) == 0
}
