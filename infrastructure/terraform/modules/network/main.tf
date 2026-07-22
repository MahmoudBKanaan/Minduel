locals {
  subnet_cidrs = [for subnet in var.subnets : subnet.cidr]
  labels = merge(var.labels, {
    application = "minduel"
    managed_by  = "terraform"
    region      = var.region
  })
}

resource "google_compute_network" "this" {
  project                         = var.project_id
  name                            = var.name
  auto_create_subnetworks         = false
  routing_mode                    = var.routing_mode
  mtu                             = 1460
  delete_default_routes_on_create = false
}

resource "google_compute_subnetwork" "workload" {
  for_each                 = var.subnets
  project                  = var.project_id
  name                     = "${var.name}-${each.key}"
  region                   = var.region
  network                  = google_compute_network.this.id
  ip_cidr_range            = each.value.cidr
  purpose                  = each.value.purpose
  role                     = each.value.role
  private_ip_google_access = each.value.private_google_access

  dynamic "secondary_ip_range" {
    for_each = each.value.secondary_ip_ranges
    content {
      range_name    = secondary_ip_range.key
      ip_cidr_range = secondary_ip_range.value



    }

  }

  log_config {
    aggregation_interval = "INTERVAL_5_SEC"
    flow_sampling        = each.value.flow_sampling
    metadata             = "INCLUDE_ALL_METADATA"

  }
}

resource "google_compute_subnetwork" "proxy_only" {
  project       = var.project_id
  name          = "${var.name}-regional-proxy"
  region        = var.region
  network       = google_compute_network.this.id
  ip_cidr_range = var.proxy_only_subnet_cidr
  purpose       = "REGIONAL_MANAGED_PROXY"
  role          = "ACTIVE"
}

resource "google_compute_router" "this" {
  project = var.project_id
  name    = "${var.name}-router"
  region  = var.region
  network = google_compute_network.this.id
}

resource "google_compute_address" "nat" {
  count        = var.nat_ip_count
  project      = var.project_id
  name         = "${var.name}-nat-${count.index + 1}"
  region       = var.region
  address_type = "EXTERNAL"
  network_tier = "PREMIUM"
}

resource "google_compute_router_nat" "this" {
  project                             = var.project_id
  name                                = "${var.name}-nat"
  router                              = google_compute_router.this.name
  region                              = var.region
  nat_ip_allocate_option              = "MANUAL_ONLY"
  nat_ips                             = google_compute_address.nat[*].self_link
  source_subnetwork_ip_ranges_to_nat  = "LIST_OF_SUBNETWORKS"
  min_ports_per_vm                    = var.nat_min_ports_per_vm
  enable_endpoint_independent_mapping = true

  dynamic "subnetwork" {
    for_each = google_compute_subnetwork.workload
    content {
      name                    = subnetwork.value.id
      source_ip_ranges_to_nat = ["ALL_IP_RANGES"]



    }

  }

  log_config {
    enable = true
    filter = "ALL"

  }
}

resource "google_compute_global_address" "private_service_access" {
  project       = var.project_id
  name          = "${var.name}-private-services"
  purpose       = "VPC_PEERING"
  address_type  = "INTERNAL"
  prefix_length = var.private_service_access_prefix_length
  network       = google_compute_network.this.id
}

resource "google_service_networking_connection" "private_services" {
  network                 = google_compute_network.this.id
  service                 = "servicenetworking.googleapis.com"
  reserved_peering_ranges = [google_compute_global_address.private_service_access.name]
}

resource "google_dns_managed_zone" "private_googleapis" {
  project     = var.project_id
  name        = "${var.name}-private-googleapis"
  dns_name    = "googleapis.com."
  description = "Restricted private path to Google APIs."
  visibility  = "private"

  private_visibility_config {
    networks {
      network_url = google_compute_network.this.id
    }

  }
}

resource "google_dns_record_set" "restricted_googleapis" {
  project      = var.project_id
  managed_zone = google_dns_managed_zone.private_googleapis.name
  name         = "restricted.googleapis.com."
  type         = "A"
  ttl          = 300
  rrdatas      = ["199.36.153.4", "199.36.153.5", "199.36.153.6", "199.36.153.7"]
}

resource "google_dns_record_set" "googleapis_wildcard" {
  project      = var.project_id
  managed_zone = google_dns_managed_zone.private_googleapis.name
  name         = "*.googleapis.com."
  type         = "CNAME"
  ttl          = 300
  rrdatas      = ["restricted.googleapis.com."]
}

resource "google_compute_firewall" "allow_proxy_to_backends" {
  project       = var.project_id
  name          = "${var.name}-allow-proxy-backends"
  network       = google_compute_network.this.name
  direction     = "INGRESS"
  priority      = 900
  source_ranges = [var.proxy_only_subnet_cidr]
  target_tags   = var.backend_target_tags

  allow {
    protocol = "tcp"
    ports    = var.backend_ports

  }

  log_config {

    metadata = "INCLUDE_ALL_METADATA"

  }
}

resource "google_compute_firewall" "allow_health_checks" {
  project       = var.project_id
  name          = "${var.name}-allow-health-checks"
  network       = google_compute_network.this.name
  direction     = "INGRESS"
  priority      = 910
  source_ranges = ["35.191.0.0/16", "130.211.0.0/22"]
  target_tags   = var.backend_target_tags

  allow {
    protocol = "tcp"
    ports    = var.backend_ports

  }

  log_config {

    metadata = "INCLUDE_ALL_METADATA"

  }
}

resource "google_compute_firewall" "allow_internal" {
  project       = var.project_id
  name          = "${var.name}-allow-internal-required"
  network       = google_compute_network.this.name
  direction     = "INGRESS"
  priority      = 1000
  source_ranges = local.subnet_cidrs

  dynamic "allow" {
    for_each = var.internal_allowed_ports
    content {
      protocol = allow.value.protocol
      ports    = allow.value.ports



    }

  }

  log_config {

    metadata = "INCLUDE_ALL_METADATA"

  }
}

resource "google_compute_firewall" "allow_iap_ssh" {
  count         = var.enable_iap_ssh ? 1 : 0
  project       = var.project_id
  name          = "${var.name}-allow-iap-ssh"
  network       = google_compute_network.this.name
  direction     = "INGRESS"
  priority      = 1100
  source_ranges = ["35.235.240.0/20"]
  target_tags   = ["iap-ssh"]

  allow {
    protocol = "tcp"
    ports    = ["22"]

  }

  log_config {

    metadata = "INCLUDE_ALL_METADATA"

  }
}

resource "google_compute_firewall" "deny_other_ingress" {
  project       = var.project_id
  name          = "${var.name}-deny-other-ingress"
  network       = google_compute_network.this.name
  direction     = "INGRESS"
  priority      = 65534
  source_ranges = ["0.0.0.0/0"]

  deny {

    protocol = "all"

  }
  log_config {
    metadata = "INCLUDE_ALL_METADATA"
  }
}





