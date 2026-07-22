locals {
  name = "minduel-eph-${replace(var.run_id, "-", "")}"
}

provider "google" {

  project = var.project_id
  region  = var.region
  zone    = var.zone

}

resource "terraform_data" "validation" {
  lifecycle {
    precondition {
      condition     = startswith(var.zone, "${var.region}-")
      error_message = "Ephemeral zone must belong to its region."







    }
    precondition {
      condition     = can(cidrhost(var.smoke_source_cidr, 0))
      error_message = "Smoke-test source must be a valid CIDR."







    }

  }
}

resource "google_compute_network" "ephemeral" {
  project                 = var.project_id
  name                    = local.name
  auto_create_subnetworks = false
  routing_mode            = "REGIONAL"
}
resource "google_compute_subnetwork" "ephemeral" {
  project                  = var.project_id
  name                     = local.name
  region                   = var.region
  network                  = google_compute_network.ephemeral.id
  ip_cidr_range            = "10.250.0.0/24"
  private_ip_google_access = true
}
resource "google_compute_firewall" "smoke" {
  project       = var.project_id
  name          = "${local.name}-smoke"
  network       = google_compute_network.ephemeral.id
  source_ranges = [var.smoke_source_cidr]
  target_tags   = [local.name]
  allow {
    protocol = "tcp"
    ports    = ["8080"]



  }
}
resource "google_compute_instance" "test" {
  project      = var.project_id
  name         = local.name
  zone         = var.zone
  machine_type = "e2-small"
  tags         = [local.name]
  boot_disk {
    initialize_params {
      image = var.source_image
      size  = 10
      type  = "pd-balanced"







    }
    kms_key_self_link = var.boot_disk_kms_key

  }
  network_interface {
    subnetwork = google_compute_subnetwork.ephemeral.id
    access_config {}

  }
  metadata_startup_script = <<-EOT
    #!/bin/bash
    set -euo pipefail
    docker pull '${var.test_image}'
    docker run -d --name minduel-smoke --restart=always --read-only --tmpfs /tmp:rw,noexec,nosuid --user 65532:65532 --cap-drop=ALL --security-opt=no-new-privileges -p 8080:8080 '${var.test_image}'
  EOT
  shielded_instance_config {
    enable_secure_boot          = true
    enable_vtpm                 = true
    enable_integrity_monitoring = true



  }
  depends_on = [terraform_data.validation]
}





