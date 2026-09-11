locals {
  nodes = { for index, zone in var.zones : tostring(index) => zone

  }
  secret_ids = toset([
    var.auth_secret_id,
    var.tls_ca_secret_id,
    var.tls_certificate_secret_id,
    var.tls_private_key_secret_id,
  ])
  labels = merge(var.labels, {
    application             = "minduel"
    component               = "redis"
    managed_by              = "terraform"
    durable_recovery_source = "false"
  })
}

resource "terraform_data" "validation" {
  lifecycle {
    precondition {
      condition     = length(distinct(var.zones)) == 3
      error_message = "Redis nodes must use three distinct zones."



    }
    precondition {
      condition     = alltrue([for zone in var.zones : startswith(zone, "${var.region}-")])
      error_message = "Redis zones must belong to the configured region."



    }
    precondition {
      condition     = var.maxmemory_mb >= 256
      error_message = "Redis memory bound is too low."



    }
    precondition {
      condition = (
        var.persistence_purpose == "operational_recovery_only"
        && var.authoritative_rebuild_source == "postgresql_rules_and_active_sessions"
      )
      error_message = "Redis is ephemeral coordination; durable recovery must come from PostgreSQL authority."
    }

  }
}

resource "google_service_account" "runtime" {
  project      = var.project_id
  account_id   = substr("${var.name}-redis", 0, 30)
  display_name = "Minduel Redis 8.8 HA nodes"
}

resource "google_secret_manager_secret_iam_member" "runtime" {
  for_each  = local.secret_ids
  project   = var.project_id
  secret_id = each.value
  role      = "roles/secretmanager.secretAccessor"
  member    = "serviceAccount:${google_service_account.runtime.email}"
}

resource "google_compute_address" "node" {
  for_each     = local.nodes
  project      = var.project_id
  name         = "${var.name}-${each.key}"
  region       = var.region
  address_type = "INTERNAL"
  subnetwork   = var.subnetwork_id
}

resource "google_compute_disk" "data" {
  for_each                  = local.nodes
  project                   = var.project_id
  name                      = "${var.name}-data-${each.key}"
  zone                      = each.value
  type                      = "pd-ssd"
  size                      = var.data_disk_size_gb
  physical_block_size_bytes = 4096
  disk_encryption_key {
    kms_key_self_link = var.boot_disk_kms_key
  }
  lifecycle {
    prevent_destroy = true
  }
}

resource "google_compute_instance" "node" {
  for_each            = local.nodes
  project             = var.project_id
  name                = "${var.name}-${each.key}"
  zone                = each.value
  machine_type        = var.machine_type
  can_ip_forward      = false
  tags                = ["minduel-redis"]
  labels              = local.labels
  deletion_protection = true

  boot_disk {
    initialize_params {
      image = var.source_image
      size  = 20
      type  = "pd-balanced"



    }
    kms_key_self_link = var.boot_disk_kms_key

  }
  attached_disk {
    source      = google_compute_disk.data[each.key].id
    device_name = "redis-data"

  }
  network_interface {
    subnetwork = var.subnetwork_id
    network_ip = google_compute_address.node[each.key].address

  }
  service_account {
    email  = google_service_account.runtime.email
    scopes = ["https://www.googleapis.com/auth/cloud-platform"]

  }
  metadata = {
    enable-oslogin         = "TRUE"
    block-project-ssh-keys = "TRUE"
    serial-port-enable     = "FALSE"

  }
  metadata_startup_script = <<-EOT
    #!/bin/bash
    set -euo pipefail
    umask 077
    token=$(curl -fsS -H 'Metadata-Flavor: Google' http://metadata.google.internal/computeMetadata/v1/instance/service-accounts/default/token | sed -n 's/.*"access_token"[[:space:]]*:[[:space:]]*"\([^"]*\)".*/\1/p')
    secret() { curl -fsS -H "Authorization: Bearer $token" "https://secretmanager.googleapis.com/v1/projects/${var.project_id}/secrets/$1/versions/latest:access" | sed -n 's/.*"data"[[:space:]]*:[[:space:]]*"\([^"]*\)".*/\1/p' | tr '_-' '/+' | base64 -d;
   
 
   
}
    mkdir -p /etc/minduel-redis /var/lib/redis
    secret '${var.auth_secret_id}' > /etc/minduel-redis/auth
    secret '${var.tls_ca_secret_id}' > /etc/minduel-redis/ca.pem
    secret '${var.tls_certificate_secret_id}' > /etc/minduel-redis/cert.pem
    secret '${var.tls_private_key_secret_id}' > /etc/minduel-redis/key.pem
    device=/dev/disk/by-id/google-redis-data
    blkid "$device" >/dev/null 2>&1 || mkfs.ext4 -F "$device"
    mountpoint -q /var/lib/redis || mount "$device" /var/lib/redis
    password=$(cat /etc/minduel-redis/auth)
    cat > /etc/minduel-redis/redis.conf <<CFG
    port 0
    tls-port 6379
    tls-cert-file /tls/cert.pem
    tls-key-file /tls/key.pem
    tls-ca-cert-file /tls/ca.pem
    tls-auth-clients yes
    requirepass $password
    masterauth $password
    protected-mode yes
    bind 0.0.0.0
    maxmemory ${var.maxmemory_mb}mb
    maxmemory-policy noeviction
    maxclients ${var.maxclients}
    lua-time-limit ${var.lua_time_limit_milliseconds}
    appendonly yes
    appendfsync everysec
    save ""
    dir /data
    ${each.key == "0" ? "" : "replicaof ${google_compute_address.node["0"].address} 6379"}
    CFG
    cat > /etc/minduel-redis/sentinel.conf <<CFG
    port 0
    tls-port 26379
    tls-cert-file /tls/cert.pem
    tls-key-file /tls/key.pem
    tls-ca-cert-file /tls/ca.pem
    tls-auth-clients yes
    tls-replication yes
    protected-mode yes
    bind 0.0.0.0
    sentinel monitor minduel ${google_compute_address.node["0"].address} 6379 2
    sentinel auth-pass minduel $password
    sentinel down-after-milliseconds minduel 5000
    sentinel failover-timeout minduel 60000
    sentinel parallel-syncs minduel 1
    CFG
    docker pull '${var.container_image}'
    docker rm -f redis >/dev/null 2>&1 || true
    docker run -d --name redis --restart=always --network=host --read-only --cap-drop=ALL --security-opt=no-new-privileges -v /etc/minduel-redis:/tls:ro -v /etc/minduel-redis/redis.conf:/redis.conf:ro -v /var/lib/redis:/data '${var.container_image}' redis-server /redis.conf
    docker rm -f redis-sentinel >/dev/null 2>&1 || true
    docker run -d --name redis-sentinel --restart=always --network=host --read-only --tmpfs /run:rw,noexec,nosuid --cap-drop=ALL --security-opt=no-new-privileges -v /etc/minduel-redis:/tls:ro -v /etc/minduel-redis/sentinel.conf:/sentinel.conf:rw '${var.container_image}' redis-sentinel /sentinel.conf
  EOT
  shielded_instance_config {
    enable_secure_boot          = true
    enable_vtpm                 = true
    enable_integrity_monitoring = true

  }
  scheduling {
    automatic_restart   = true
    on_host_maintenance = "MIGRATE"
    provisioning_model  = "STANDARD"

  }
  lifecycle {
    prevent_destroy = true
  }
  depends_on = [terraform_data.validation, google_secret_manager_secret_iam_member.runtime]
}

resource "google_compute_firewall" "clients" {
  project       = var.project_id
  name          = "${var.name}-clients"
  network       = var.network_id
  direction     = "INGRESS"
  source_ranges = var.client_source_ranges
  target_tags   = ["minduel-redis"]
  allow {
    protocol = "tcp"
    ports    = ["6379", "26379"]

  }
  log_config {
    metadata = "INCLUDE_ALL_METADATA"
  }
}

resource "google_compute_firewall" "cluster" {
  project       = var.project_id
  name          = "${var.name}-cluster"
  network       = var.network_id
  direction     = "INGRESS"
  source_ranges = [var.node_cidr]
  target_tags   = ["minduel-redis"]
  allow {
    protocol = "tcp"
    ports    = ["6379", "26379"]

  }
  log_config {
    metadata = "INCLUDE_ALL_METADATA"
  }
}

resource "google_monitoring_alert_policy" "node_down" {
  for_each              = local.nodes
  project               = var.project_id
  display_name          = "Minduel Redis node ${each.key} unavailable"
  combiner              = "OR"
  severity              = "CRITICAL"
  notification_channels = var.notification_channels
  conditions {
    display_name = "Redis VM telemetry absent"
    condition_absent {
      filter   = "resource.type=\"gce_instance\" AND metric.type=\"compute.googleapis.com/instance/uptime\" AND resource.labels.instance_id=\"${google_compute_instance.node[each.key].instance_id}\""
      duration = "300s"



    }

  }
}





