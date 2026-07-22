locals {
  labels  = merge(var.labels, { application = "minduel", component = "turn", managed_by = "terraform" })
  secrets = toset([var.auth_secret_id, var.tls_certificate_secret_id, var.tls_private_key_secret_id])
}

resource "terraform_data" "validation" {
  lifecycle {
    precondition {
      condition     = length(var.zones) >= 2 && alltrue([for zone in var.zones : startswith(zone, "${var.region}-")])
      error_message = "TURN requires at least two approved regional zones."



    }
    precondition {
      condition     = var.relay_min_port >= 49152 && var.relay_max_port <= 65535 && var.relay_max_port > var.relay_min_port
      error_message = "TURN relay range must be explicit and bounded."



    }
    precondition {
      condition     = var.user_quota > 0 && var.total_quota >= var.user_quota && var.max_bps > 0
      error_message = "TURN quotas must be positive and coherent."



    }
    precondition {
      condition     = !var.autoscaling_enabled ? true : try(can(regex("^CAP-[0-9]{4,}$", var.capacity_evidence_id)), false)
      error_message = "TURN autoscaling requires approved measured-capacity evidence."



    }

  }
}

resource "google_service_account" "runtime" {
  project      = var.project_id
  account_id   = substr("${var.name}-turn", 0, 30)
  display_name = "Minduel TURN runtime"
}
resource "google_secret_manager_secret_iam_member" "runtime" {
  for_each  = local.secrets
  project   = var.project_id
  secret_id = each.value
  role      = "roles/secretmanager.secretAccessor"
  member    = "serviceAccount:${google_service_account.runtime.email}"
}
resource "google_compute_health_check" "turn" {
  project             = var.project_id
  name                = "${var.name}-turn"
  timeout_sec         = 5
  check_interval_sec  = 10
  healthy_threshold   = 2
  unhealthy_threshold = 3
  tcp_health_check {
    port = 3478
  }
  log_config {
    enable = true
  }
}
resource "google_compute_instance_template" "turn" {
  project      = var.project_id
  name_prefix  = "${var.name}-turn-"
  machine_type = var.machine_type
  tags         = ["minduel-turn"]
  labels       = local.labels
  disk {
    source_image = var.source_image
    boot         = true
    auto_delete  = true
    disk_type    = "pd-balanced"
    disk_size_gb = 20
    disk_encryption_key {
      kms_key_self_link = var.boot_disk_kms_key
    }

  }
  network_interface {
    subnetwork = var.subnetwork_id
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
    mkdir -p /etc/minduel-turn/tls
    secret '${var.auth_secret_id}' > /etc/minduel-turn/auth-secret
    secret '${var.tls_certificate_secret_id}' > /etc/minduel-turn/tls/tls.crt
    secret '${var.tls_private_key_secret_id}' > /etc/minduel-turn/tls/tls.key
    auth=$(cat /etc/minduel-turn/auth-secret)
    cat > /etc/minduel-turn/turnserver.conf <<CFG
    listening-port=3478
    tls-listening-port=5349
    min-port=${var.relay_min_port}
    max-port=${var.relay_max_port}
    use-auth-secret
    static-auth-secret=$auth
    realm=${var.realm}
    fingerprint
    user-quota=${var.user_quota}
    total-quota=${var.total_quota}
    max-bps=${var.max_bps}
    stale-nonce=300
    no-multicast-peers
    no-loopback-peers
    cert=/run/turn/tls/tls.crt
    pkey=/run/turn/tls/tls.key
    no-tlsv1
    no-tlsv1_1
    no-cli
    log-file=stdout
    CFG
    docker pull '${var.container_image}'
    docker rm -f coturn >/dev/null 2>&1 || true
    docker run -d --name coturn --restart=always --network=host --read-only --cap-drop=ALL --security-opt=no-new-privileges -v /etc/minduel-turn:/run/turn:ro '${var.container_image}' -c /run/turn/turnserver.conf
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
    create_before_destroy = true
  }
  depends_on = [terraform_data.validation, google_secret_manager_secret_iam_member.runtime]
}
resource "google_compute_region_instance_group_manager" "turn" {
  project                   = var.project_id
  name                      = "${var.name}-turn"
  region                    = var.region
  distribution_policy_zones = sort(tolist(var.zones))
  base_instance_name        = "${var.name}-turn"
  target_size               = var.min_replicas
  version {
    instance_template = google_compute_instance_template.turn.id
  }
  auto_healing_policies {
    health_check      = google_compute_health_check.turn.id
    initial_delay_sec = 90

  }
}
resource "google_compute_region_autoscaler" "turn" {
  count   = var.autoscaling_enabled ? 1 : 0
  project = var.project_id
  name    = "${var.name}-turn"
  region  = var.region
  target  = google_compute_region_instance_group_manager.turn.id
  autoscaling_policy {
    min_replicas    = var.min_replicas
    max_replicas    = var.max_replicas
    cooldown_period = 120
    cpu_utilization {
      target = 0.60
    }

  }
}
resource "google_compute_address" "udp" {
  project = var.project_id
  name    = "${var.name}-turn-udp"
  region  = var.region

}
resource "google_compute_address" "tls" {
  project = var.project_id
  name    = "${var.name}-turn-tls"
  region  = var.region

}
resource "google_compute_region_backend_service" "udp" {
  project               = var.project_id
  name                  = "${var.name}-turn-udp"
  region                = var.region
  protocol              = "UDP"
  load_balancing_scheme = "EXTERNAL"
  health_checks         = [google_compute_health_check.turn.id]
  backend {
    group = google_compute_region_instance_group_manager.turn.instance_group
  }
}
resource "google_compute_region_backend_service" "tcp" {
  project               = var.project_id
  name                  = "${var.name}-turn-tls"
  region                = var.region
  protocol              = "TCP"
  load_balancing_scheme = "EXTERNAL"
  health_checks         = [google_compute_health_check.turn.id]
  backend {
    group = google_compute_region_instance_group_manager.turn.instance_group
  }
}
resource "google_compute_forwarding_rule" "udp_listener" {
  project               = var.project_id
  name                  = "${var.name}-turn-udp"
  region                = var.region
  ip_address            = google_compute_address.udp.id
  ip_protocol           = "UDP"
  ports                 = ["3478"]
  load_balancing_scheme = "EXTERNAL"
  backend_service       = google_compute_region_backend_service.udp.id
}
resource "google_compute_forwarding_rule" "udp_relay" {
  project               = var.project_id
  name                  = "${var.name}-turn-relay"
  region                = var.region
  ip_address            = google_compute_address.udp.id
  ip_protocol           = "UDP"
  port_range            = "${var.relay_min_port}-${var.relay_max_port}"
  load_balancing_scheme = "EXTERNAL"
  backend_service       = google_compute_region_backend_service.udp.id
}
resource "google_compute_forwarding_rule" "tls" {
  project               = var.project_id
  name                  = "${var.name}-turn-tls"
  region                = var.region
  ip_address            = google_compute_address.tls.id
  ip_protocol           = "TCP"
  ports                 = ["5349"]
  load_balancing_scheme = "EXTERNAL"
  backend_service       = google_compute_region_backend_service.tcp.id
}
resource "google_compute_firewall" "turn" {
  project       = var.project_id
  name          = "${var.name}-turn"
  network       = var.network_id
  direction     = "INGRESS"
  source_ranges = ["0.0.0.0/0"]
  target_tags   = ["minduel-turn"]
  allow {
    protocol = "udp"
    ports    = ["3478", "${var.relay_min_port}-${var.relay_max_port}"]



  }
  allow {
    protocol = "tcp"
    ports    = ["3478", "5349"]



  }
  log_config {
    metadata = "INCLUDE_ALL_METADATA"
  }
}





