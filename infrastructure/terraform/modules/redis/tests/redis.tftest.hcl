mock_provider "google" {}

variables {
  project_id                = "minduel-staging-001"
  name                      = "minduel-staging"
  zones                     = ["me-central2-a", "me-central2-b", "me-central2-c"]
  network_id                = "projects/example/global/networks/minduel"
  subnetwork_id             = "projects/example/regions/me-central2/subnetworks/private-app"
  node_cidr                 = "10.42.0.0/24"
  client_source_ranges      = ["10.40.0.0/24"]
  source_image              = "projects/cos-cloud/global/images/cos-125-19216-0-0"
  boot_disk_kms_key         = "projects/example/locations/me-central2/keyRings/data/cryptoKeys/redis"
  container_image           = "docker.io/library/redis:8.8.0@sha256:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
  auth_secret_id            = "redis-auth"
  tls_ca_secret_id          = "redis-ca"
  tls_certificate_secret_id = "redis-cert"
  tls_private_key_secret_id = "redis-key"
}

run "private_tls_redis_8_8_ha" {
  command = plan

  override_resource {
    target          = google_compute_address.node
    override_during = plan
    values = {
      address = "10.42.0.10"
    }
  }

  assert {
    condition     = length(google_compute_instance.node) == 3
    error_message = "Three fault-domain-separated Redis nodes are required."















  }
  assert {
    condition     = alltrue([for node in google_compute_instance.node : length(node.network_interface[0].access_config) == 0])
    error_message = "Redis nodes must not have public interfaces."















  }
  assert {
    condition     = alltrue([for node in google_compute_instance.node : node.deletion_protection])
    error_message = "Redis node deletion protection is required."















  }
  assert {
    condition     = alltrue([for disk in google_compute_disk.data : disk.disk_encryption_key[0].kms_key_self_link != null])
    error_message = "Redis data disks must use CMEK."















  }
  assert {
    condition     = alltrue([for node in google_compute_instance.node : strcontains(node.metadata_startup_script, "tls-port 6379") && strcontains(node.metadata_startup_script, "port 0")])
    error_message = "Redis must expose only its TLS data port."















  }
  assert {
    condition = alltrue([
      for node in google_compute_instance.node :
      strcontains(node.metadata_startup_script, "maxmemory 2048mb") &&
      strcontains(node.metadata_startup_script, "maxmemory-policy noeviction") &&
      strcontains(node.metadata_startup_script, "maxclients 10000") &&
      strcontains(node.metadata_startup_script, "lua-time-limit 50")
    ])
    error_message = "Redis bounded memory, client and script execution configuration is required."















  }
  assert {
    condition     = alltrue([for node in google_compute_instance.node : strcontains(node.metadata_startup_script, "sentinel monitor minduel")])
    error_message = "TLS Sentinel quorum configuration is required."















  }
  assert {
    condition     = length(google_monitoring_alert_policy.node_down) == 3
    error_message = "Every Redis node requires an availability alert."















  }
  assert {
    condition = alltrue([
      for node in google_compute_instance.node :
      strcontains(node.metadata_startup_script, "appendonly yes") &&
      strcontains(node.metadata_startup_script, "appendfsync everysec") &&
      strcontains(node.metadata_startup_script, "save \"\"")
    ])
    error_message = "Redis persistence must be bounded to operational AOF recovery with RDB snapshots disabled."
  }
  assert {
    condition     = alltrue([for node in google_compute_instance.node : node.labels.durable_recovery_source == "false"])
    error_message = "Redis must be labelled as non-authoritative for durable recovery."
  }
}





