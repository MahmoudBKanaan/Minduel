locals {
  labels = merge(var.labels, {
    application = "minduel"
    component   = "admin-web"
    access      = "privileged"
    managed_by  = "terraform"
  })
  startup_script = <<-EOT
    #!/bin/bash
    set -euo pipefail
    umask 027
    docker-credential-gcr configure-docker --registries=${var.artifact_registry_host}
    docker pull '${var.container_image}'
    docker rm -f minduel-admin-web >/dev/null 2>&1 || true
    docker run --detach --name minduel-admin-web --restart=always \
      --network=host --read-only --tmpfs /tmp:rw,noexec,nosuid,size=32m \
      --cap-drop=ALL --security-opt=no-new-privileges '${var.container_image}'
  EOT
}

resource "terraform_data" "validation" {
  lifecycle {
    precondition {
      condition     = var.min_replicas >= 2 && var.max_replicas >= var.min_replicas
      error_message = "Administration origin requires at least two replicas."



    }
    precondition {
      condition     = alltrue([for zone in var.zones : startswith(zone, "${var.region}-")])
      error_message = "All zones must belong to the configured region."



    }

  }
}

resource "google_service_account" "runtime" {
  project      = var.project_id
  account_id   = substr("${var.name}-runtime", 0, 30)
  display_name = "Minduel administration web origin"
  description  = "Separate identity for the privileged administration origin."
}

resource "google_project_iam_member" "runtime" {
  for_each = toset(["roles/artifactregistry.reader", "roles/logging.logWriter", "roles/monitoring.metricWriter"])
  project  = var.project_id
  role     = each.value
  member   = "serviceAccount:${google_service_account.runtime.email}"
}

resource "google_compute_health_check" "autohealing" {
  project             = var.project_id
  name                = "${var.name}-autohealing"
  check_interval_sec  = 10
  timeout_sec         = 5
  healthy_threshold   = 2
  unhealthy_threshold = 3

  http_health_check {
    port         = var.container_port
    request_path = var.health_check_path

  }
  log_config {
    enable = true
  }
}

resource "google_compute_instance_template" "this" {
  project        = var.project_id
  name_prefix    = "${var.name}-"
  machine_type   = var.machine_type
  can_ip_forward = false
  tags           = ["minduel-admin-origin"]
  labels         = local.labels

  disk {
    source_image = var.source_image
    auto_delete  = true
    boot         = true
    disk_size_gb = 20
    disk_type    = "pd-balanced"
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
  metadata_startup_script = local.startup_script

  shielded_instance_config {
    enable_secure_boot          = true
    enable_vtpm                 = true
    enable_integrity_monitoring = true

  }
  scheduling {
    automatic_restart   = true
    on_host_maintenance = "MIGRATE"
    preemptible         = false
    provisioning_model  = "STANDARD"

  }

  lifecycle {

    create_before_destroy = true

  }
  depends_on = [terraform_data.validation, google_project_iam_member.runtime]
}

resource "google_compute_region_instance_group_manager" "this" {
  project                   = var.project_id
  name                      = var.name
  region                    = var.region
  distribution_policy_zones = sort(tolist(var.zones))
  base_instance_name        = var.name
  target_size               = var.min_replicas
  wait_for_instances        = true

  version {

    instance_template = google_compute_instance_template.this.id

  }
  named_port {
    name = "http"
    port = var.container_port

  }
  auto_healing_policies {
    health_check      = google_compute_health_check.autohealing.id
    initial_delay_sec = 120

  }
  update_policy {
    type                           = "PROACTIVE"
    minimal_action                 = "REPLACE"
    most_disruptive_allowed_action = "REPLACE"
    replacement_method             = "SUBSTITUTE"
    max_surge_fixed                = 1
    max_unavailable_fixed          = 0
    min_ready_sec                  = 30

  }
}

resource "google_compute_region_autoscaler" "this" {
  project = var.project_id
  name    = "${var.name}-autoscaler"
  region  = var.region
  target  = google_compute_region_instance_group_manager.this.id
  autoscaling_policy {
    min_replicas    = var.min_replicas
    max_replicas    = var.max_replicas
    cooldown_period = 120
    cpu_utilization {
      target = var.target_cpu_utilization
    }

  }
}

resource "google_compute_firewall" "proxy_only" {
  project       = var.project_id
  name          = "${var.name}-proxy-only"
  network       = var.network_id
  direction     = "INGRESS"
  priority      = 800
  source_ranges = [var.proxy_only_subnet_cidr]
  target_tags   = ["minduel-admin-origin"]
  allow {
    protocol = "tcp"
    ports    = [tostring(var.container_port)]

  }
  log_config {
    metadata = "INCLUDE_ALL_METADATA"
  }
}

resource "google_compute_firewall" "health_checks" {
  project       = var.project_id
  name          = "${var.name}-health-checks"
  network       = var.network_id
  direction     = "INGRESS"
  priority      = 810
  source_ranges = ["35.191.0.0/16", "130.211.0.0/22"]
  target_tags   = ["minduel-admin-origin"]
  allow {
    protocol = "tcp"
    ports    = [tostring(var.container_port)]

  }
  log_config {
    metadata = "INCLUDE_ALL_METADATA"
  }
}





