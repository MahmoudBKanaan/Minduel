locals {
  labels     = merge(var.labels, { application = "minduel", component = "livekit", managed_by = "terraform" })
  secret_ids = toset([var.redis_auth_secret_id, var.redis_ca_secret_id, var.livekit_keys_secret_id])
}

resource "terraform_data" "validation" {
  lifecycle {
    precondition {
      condition     = length(var.zones) >= 2 && alltrue([for zone in var.zones : startswith(zone, "${var.region}-")])
      error_message = "LiveKit requires at least two zones in its approved region."



    }
    precondition {
      condition     = var.min_replicas >= 2 && var.max_replicas >= var.min_replicas
      error_message = "LiveKit autoscaling bounds are invalid."



    }
    precondition {
      condition     = !var.autoscaling_enabled ? true : try(can(regex("^CAP-[0-9]{4,}$", var.capacity_evidence_id)), false)
      error_message = "LiveKit autoscaling requires approved measured-capacity evidence."



    }

  }
}

resource "google_service_account" "runtime" {
  project      = var.project_id
  account_id   = substr("${var.name}-livekit", 0, 30)
  display_name = "Minduel LiveKit runtime"
}

resource "google_secret_manager_secret_iam_member" "runtime" {
  for_each  = local.secret_ids
  project   = var.project_id
  secret_id = each.value
  role      = "roles/secretmanager.secretAccessor"
  member    = "serviceAccount:${google_service_account.runtime.email}"
}

resource "google_compute_health_check" "livekit" {
  project             = var.project_id
  name                = "${var.name}-livekit"
  timeout_sec         = 5
  check_interval_sec  = 10
  healthy_threshold   = 2
  unhealthy_threshold = 3
  http_health_check {
    port         = 7880
    request_path = "/"

  }
  log_config {
    enable = true
  }
}

resource "google_compute_instance_template" "livekit" {
  project        = var.project_id
  name_prefix    = "${var.name}-livekit-"
  machine_type   = var.machine_type
  tags           = ["minduel-livekit"]
  labels         = local.labels
  can_ip_forward = false
  disk {
    source_image = var.source_image
    boot         = true
    auto_delete  = true
    disk_type    = "pd-balanced"
    disk_size_gb = 30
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
    mkdir -p /etc/minduel-livekit
    secret '${var.redis_auth_secret_id}' > /etc/minduel-livekit/redis-auth
    secret '${var.redis_ca_secret_id}' > /etc/minduel-livekit/redis-ca.pem
    secret '${var.livekit_keys_secret_id}' > /etc/minduel-livekit/keys.yaml
    password=$(cat /etc/minduel-livekit/redis-auth)
    cat > /etc/minduel-livekit/livekit.yaml <<CFG
    port: 7880
    rtc:
      tcp_port: 7881
      udp_port: 7882
      use_external_ip: true
    redis:
      address: ${var.redis_tls_endpoint}
      password: "$password"
      use_tls: true
      tls:
        ca_file: /run/livekit/redis-ca.pem
    room:
      auto_create: false
      max_participants: 2
      enabled_codecs:
        - mime: audio/opus
    logging:
      level: info
    CFG
    printf 'keys:\n' >> /etc/minduel-livekit/livekit.yaml
    sed 's/^/  /' /etc/minduel-livekit/keys.yaml >> /etc/minduel-livekit/livekit.yaml
    docker pull '${var.container_image}'
    docker rm -f livekit >/dev/null 2>&1 || true
    docker run -d --name livekit --restart=always --network=host --read-only --cap-drop=ALL --security-opt=no-new-privileges -v /etc/minduel-livekit:/run/livekit:ro '${var.container_image}' --config /run/livekit/livekit.yaml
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

resource "google_compute_region_instance_group_manager" "livekit" {
  project                   = var.project_id
  name                      = "${var.name}-livekit"
  region                    = var.region
  distribution_policy_zones = sort(tolist(var.zones))
  base_instance_name        = "${var.name}-livekit"
  target_size               = var.min_replicas
  version {
    instance_template = google_compute_instance_template.livekit.id
  }
  named_port {
    name = "api"
    port = 7880

  }
  named_port {
    name = "rtc-tcp"
    port = 7881

  }
  auto_healing_policies {
    health_check      = google_compute_health_check.livekit.id
    initial_delay_sec = 120

  }
  update_policy {
    type                  = "PROACTIVE"
    minimal_action        = "REPLACE"
    replacement_method    = "SUBSTITUTE"
    max_surge_fixed       = 1
    max_unavailable_fixed = 0

  }
}

resource "google_compute_region_autoscaler" "livekit" {
  count   = var.autoscaling_enabled ? 1 : 0
  project = var.project_id
  name    = "${var.name}-livekit"
  region  = var.region
  target  = google_compute_region_instance_group_manager.livekit.id
  autoscaling_policy {
    min_replicas    = var.min_replicas
    max_replicas    = var.max_replicas
    cooldown_period = 120
    cpu_utilization {
      target = 0.60
    }

  }
}

resource "google_compute_address" "media" {
  project = var.project_id
  name    = "${var.name}-livekit"
  region  = var.region
}
resource "google_compute_region_backend_service" "tcp" {
  project               = var.project_id
  name                  = "${var.name}-livekit-tcp"
  region                = var.region
  protocol              = "TCP"
  load_balancing_scheme = "EXTERNAL"
  health_checks         = [google_compute_health_check.livekit.id]
  backend {
    group = google_compute_region_instance_group_manager.livekit.instance_group
  }
}
resource "google_compute_region_backend_service" "udp" {
  project               = var.project_id
  name                  = "${var.name}-livekit-udp"
  region                = var.region
  protocol              = "UDP"
  load_balancing_scheme = "EXTERNAL"
  health_checks         = [google_compute_health_check.livekit.id]
  backend {
    group = google_compute_region_instance_group_manager.livekit.instance_group
  }
}
resource "google_compute_forwarding_rule" "tcp" {
  project               = var.project_id
  name                  = "${var.name}-livekit-tcp"
  region                = var.region
  ip_address            = google_compute_address.media.id
  ip_protocol           = "TCP"
  ports                 = ["7880", "7881"]
  load_balancing_scheme = "EXTERNAL"
  backend_service       = google_compute_region_backend_service.tcp.id
}
resource "google_compute_forwarding_rule" "udp" {
  project               = var.project_id
  name                  = "${var.name}-livekit-udp"
  region                = var.region
  ip_address            = google_compute_address.media.id
  ip_protocol           = "UDP"
  ports                 = ["7882"]
  load_balancing_scheme = "EXTERNAL"
  backend_service       = google_compute_region_backend_service.udp.id
}
resource "google_compute_firewall" "media" {
  project       = var.project_id
  name          = "${var.name}-livekit-media"
  network       = var.network_id
  direction     = "INGRESS"
  source_ranges = ["0.0.0.0/0"]
  target_tags   = ["minduel-livekit"]
  allow {
    protocol = "tcp"
    ports    = ["7880", "7881"]

  }
  allow {
    protocol = "udp"
    ports    = ["7882"]

  }
  log_config {
    metadata = "INCLUDE_ALL_METADATA"
  }
}





