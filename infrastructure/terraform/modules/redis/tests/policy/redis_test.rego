package minduel.terraform.redis

import rego.v1

test_secure_redis_node if {
  result := deny with input as {
    "resource_changes": [{
      "type": "google_compute_instance",
      "change": {"after": {
        "deletion_protection": true,
        "network_interface": [{"access_config": []}],
        "metadata_startup_script": "port 0\ntls-port 6379\nmaxmemory-policy noeviction",
      }},
    }],
  }
  count(result) == 0
}

test_public_redis_node_denied if {
  "Redis node has a public access configuration" in deny with input as {
    "resource_changes": [{
      "type": "google_compute_instance",
      "change": {"after": {
        "deletion_protection": true,
        "network_interface": [{"access_config": [{}]}],
        "metadata_startup_script": "tls-port 6379\nmaxmemory-policy noeviction",
      }},
    }],
  }
}
