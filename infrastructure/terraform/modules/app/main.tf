locals {
  labels = merge(var.labels, {
    application = "minduel"
    component   = "backend"
    managed_by  = "terraform"
  })
  environment_arguments = join(" ", [for key, value in var.runtime_environment : "--env ${key}=${value}"])
  startup_script        = <<-EOT
    #!/bin/bash
    set -euo pipefail
    umask 027
    docker-credential-gcr configure-docker --registries=${var.artifact_registry_host}
    token=$(curl -fsS -H 'Metadata-Flavor: Google' http://metadata.google.internal/computeMetadata/v1/instance/service-accounts/default/token | sed -n 's/.*"access_token"[[:space:]]*:[[:space:]]*"\([^"]*\)".*/\1/p')
    mkdir -p /etc/minduel-signing
    curl -fsS -H "Authorization: Bearer $token" "https://secretmanager.googleapis.com/v1/projects/${var.project_id}/secrets/${var.container_signing_public_key_secret_id}/versions/latest:access" | sed -n 's/.*"data"[[:space:]]*:[[:space:]]*"\([^"]*\)".*/\1/p' | tr '_-' '/+' | base64 -d > /etc/minduel-signing/public-key.pem
    docker pull '${var.signature_verifier_image}'
    docker run --rm --read-only --cap-drop=ALL --security-opt=no-new-privileges -v /etc/minduel-signing/public-key.pem:/keys/public-key.pem:ro '${var.signature_verifier_image}' verify --key /keys/public-key.pem '${var.container_image}'
    docker pull '${var.container_image}'
    docker rm -f minduel-backend >/dev/null 2>&1 || true
    docker run --detach --name minduel-backend --restart=always \
      --network=host --read-only --tmpfs /tmp:rw,noexec,nosuid,size=128m \
      --user ${var.runtime_uid}:${var.runtime_uid} --pids-limit=256 \
      --cap-drop=ALL --security-opt=no-new-privileges ${local.environment_arguments} \
      '${var.container_image}'
  EOT
}

resource "terraform_data" "validation" {
  lifecycle {
    precondition {
      condition     = var.min_replicas >= 2 && var.max_replicas >= var.min_replicas
      error_message = "min_replicas must be at least two and max_replicas must not be lower."



    }
    precondition {
      condition     = alltrue([for zone in var.zones : startswith(zone, "${var.region}-")])
      error_message = "Every MIG zone must belong to the configured region."



    }
    precondition {
      condition     = alltrue([for key in keys(var.runtime_environment) : !can(regex("(?i)(secret|password|token|private|credential|key)", key))])
      error_message = "Secret-like runtime environment keys are forbidden in Terraform state."



    }
    precondition {
      condition     = !var.autoscaling_enabled ? true : try(can(regex("^CAP-[0-9]{4,}$", var.capacity_evidence_id)), false)
      error_message = "Autoscaling requires approved CAP-nnnn measured-capacity evidence."



    }

  }
}

resource "google_service_account" "runtime" {
  project      = var.project_id
  account_id   = substr("${var.name}-runtime", 0, 30)
  display_name = "Minduel Spring Boot runtime"
  description  = "Dedicated least-privilege identity for the Minduel backend MIG."
}

resource "google_project_iam_member" "runtime" {
  for_each = var.service_account_roles
  project  = var.project_id
  role     = each.value
  member   = "serviceAccount:${google_service_account.runtime.email}"
}

resource "google_secret_manager_secret_iam_member" "container_signing_key" {
  project   = var.project_id
  secret_id = var.container_signing_public_key_secret_id
  role      = "roles/secretmanager.secretAccessor"
  member    = "serviceAccount:${google_service_account.runtime.email}"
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
  tags           = ["minduel-backend"]
  labels         = local.labels

  disk {
    source_image = var.source_image
    auto_delete  = true
    boot         = true
    disk_size_gb = var.boot_disk_size_gb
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
  depends_on = [terraform_data.validation, google_project_iam_member.runtime, google_secret_manager_secret_iam_member.container_signing_key]
}

resource "google_compute_region_instance_group_manager" "this" {
  project                   = var.project_id
  name                      = var.name
  region                    = var.region
  distribution_policy_zones = sort(tolist(var.zones))
  base_instance_name        = var.name
  target_size               = var.min_replicas
  wait_for_instances        = true
  wait_for_instances_status = "STABLE"

  version {

    instance_template = google_compute_instance_template.this.id

  }

  named_port {
    name = "http"
    port = var.container_port

  }

  auto_healing_policies {
    health_check      = google_compute_health_check.autohealing.id
    initial_delay_sec = var.initial_delay_seconds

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
  count   = var.autoscaling_enabled ? 1 : 0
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

    scale_in_control {
      max_scaled_in_replicas {
        fixed = 1
      }
      time_window_sec = 300



    }

  }
}





