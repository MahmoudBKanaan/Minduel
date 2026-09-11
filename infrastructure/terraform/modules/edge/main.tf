locals {
  labels = merge(var.labels, {
    application = "minduel"
    managed_by  = "terraform"
    region      = var.region
  })
}

resource "terraform_data" "validation" {
  lifecycle {
    precondition {
      condition     = var.frontend_subnet_id != var.proxy_only_subnet_id
      error_message = "The forwarding rule must not use the proxy-only subnet as its frontend subnet."



    }

  }
}

resource "google_dns_managed_zone" "public" {
  project     = var.project_id
  name        = var.dns_zone_name
  dns_name    = var.dns_zone_dns_name
  description = "Minduel public edge zone for ${var.domain}."
  visibility  = "public"
  labels      = local.labels

  dnssec_config {

    state = "on"

  }
}

resource "google_certificate_manager_dns_authorization" "this" {
  project  = var.project_id
  name     = "${var.name}-dns-auth"
  location = var.region
  domain   = var.domain
  labels   = local.labels
}

resource "google_dns_record_set" "certificate_authorization" {
  project      = var.project_id
  managed_zone = google_dns_managed_zone.public.name
  name         = google_certificate_manager_dns_authorization.this.dns_resource_record[0].name
  type         = google_certificate_manager_dns_authorization.this.dns_resource_record[0].type
  ttl          = 300
  rrdatas      = [google_certificate_manager_dns_authorization.this.dns_resource_record[0].data]
}

resource "google_certificate_manager_certificate" "this" {
  project  = var.project_id
  name     = "${var.name}-certificate"
  location = var.region
  labels   = local.labels

  managed {
    domains            = [var.domain]
    dns_authorizations = [google_certificate_manager_dns_authorization.this.id]

  }

  depends_on = [google_dns_record_set.certificate_authorization]
}

resource "google_compute_region_security_policy" "this" {
  project     = var.project_id
  name        = "${var.name}-armor"
  region      = var.region
  description = "Regional Cloud Armor policy for Minduel public HTTPS traffic."
  type        = "CLOUD_ARMOR"

}

resource "google_compute_region_security_policy_rule" "emergency_deny" {
  count           = length(var.emergency_deny_cidrs) == 0 ? 0 : 1
  project         = var.project_id
  region          = var.region
  security_policy = google_compute_region_security_policy.this.name
  priority        = 100
  action          = "deny(403)"
  description     = "Incident-authorised temporary emergency deny list; expiry is managed by the caller."

  match {
    versioned_expr = "SRC_IPS_V1"
    config {
      src_ip_ranges = var.emergency_deny_cidrs
    }
  }
}

resource "google_compute_region_security_policy_rule" "ip_rate_limit" {
  project         = var.project_id
  region          = var.region
  security_policy = google_compute_region_security_policy.this.name
  priority        = 1110
  action          = "rate_based_ban"
  description     = "Bound per-source request cost before application processing."

  match {
    versioned_expr = "SRC_IPS_V1"
    config {
      src_ip_ranges = ["*"]
    }
  }

  rate_limit_options {
    conform_action   = "allow"
    exceed_action    = "deny(429)"
    enforce_on_key   = "IP"
    ban_duration_sec = var.ip_ban_duration_seconds

    rate_limit_threshold {
      count        = var.ip_requests_per_minute
      interval_sec = 60
    }
    ban_threshold {
      count        = var.ip_ban_threshold_per_minute
      interval_sec = 60
    }
  }
}

resource "google_compute_region_security_policy_rule" "suspected_bot_rate_limit" {
  project         = var.project_id
  region          = var.region
  security_policy = google_compute_region_security_policy.this.name
  priority        = 1100
  action          = "rate_based_ban"
  description     = "Constrain absent or recognisably automated user agents."

  match {
    expr {
      expression = "!has(request.headers['user-agent']) || request.headers['user-agent'].lower().matches('.*(bot|crawler|spider|scanner).*')"
    }
  }

  rate_limit_options {
    conform_action   = "allow"
    exceed_action    = "deny(429)"
    enforce_on_key   = "IP"
    ban_duration_sec = var.bot_ban_duration_seconds

    rate_limit_threshold {
      count        = var.bot_requests_per_minute
      interval_sec = 60
    }
  }
}

resource "google_compute_region_security_policy_rule" "sqli" {
  project         = var.project_id
  region          = var.region
  security_policy = google_compute_region_security_policy.this.name
  priority        = 1000
  action          = "deny(403)"
  description     = "Block SQL injection patterns."
  preview         = var.cloud_armor_preview

  match {

    expr { expression = "evaluatePreconfiguredWaf('sqli-v33-stable')" }

  }
}

resource "google_compute_region_security_policy_rule" "xss" {
  project         = var.project_id
  region          = var.region
  security_policy = google_compute_region_security_policy.this.name
  priority        = 1010
  action          = "deny(403)"
  description     = "Block cross-site scripting patterns."
  preview         = var.cloud_armor_preview

  match {

    expr { expression = "evaluatePreconfiguredWaf('xss-v33-stable')" }

  }
}

resource "google_compute_region_security_policy_rule" "lfi_rfi_rce" {
  for_each = { lfi = 1020, rfi = 1030, rce = 1040

  }

  project         = var.project_id
  region          = var.region
  security_policy = google_compute_region_security_policy.this.name
  priority        = each.value
  action          = "deny(403)"
  description     = "Block ${upper(each.key)} patterns."
  preview         = var.cloud_armor_preview

  match {

    expr { expression = "evaluatePreconfiguredWaf('${each.key}-v33-stable')" }

  }
}

resource "google_compute_region_security_policy_rule" "default" {
  project         = var.project_id
  region          = var.region
  security_policy = google_compute_region_security_policy.this.name
  priority        = 2147483647
  action          = "allow"
  description     = "Default public application traffic after WAF evaluation."

  match {
    versioned_expr = "SRC_IPS_V1"
    config {
      src_ip_ranges = ["*"]
    }

  }
}

resource "google_compute_region_health_check" "backend" {
  project             = var.project_id
  name                = "${var.name}-readiness"
  region              = var.region
  check_interval_sec  = 10
  timeout_sec         = 5
  healthy_threshold   = 2
  unhealthy_threshold = 3

  http_health_check {
    port         = var.health_check_port
    request_path = var.health_check_path

  }

  log_config {

    enable = true

  }
}

resource "google_compute_region_backend_service" "backend" {
  project                         = var.project_id
  name                            = "${var.name}-backend"
  region                          = var.region
  protocol                        = var.backend_protocol
  port_name                       = var.backend_port_name
  load_balancing_scheme           = "EXTERNAL_MANAGED"
  timeout_sec                     = 30
  connection_draining_timeout_sec = 30
  session_affinity                = "NONE"
  health_checks                   = [google_compute_region_health_check.backend.id]
  security_policy                 = google_compute_region_security_policy.this.id

  dynamic "backend" {
    for_each = var.backend_groups
    content {
      group           = backend.value
      balancing_mode  = "UTILIZATION"
      capacity_scaler = 1



    }

  }

  log_config {
    enable      = true
    sample_rate = 1

  }

  depends_on = [google_compute_region_security_policy_rule.default]
}

resource "google_compute_region_ssl_policy" "https" {
  project         = var.project_id
  name            = "${var.name}-tls"
  region          = var.region
  profile         = "RESTRICTED"
  min_tls_version = "TLS_1_2"
}

resource "google_compute_region_url_map" "https" {
  project         = var.project_id
  name            = "${var.name}-https-map"
  region          = var.region
  default_service = google_compute_region_backend_service.backend.id

  host_rule {
    hosts        = [var.domain]
    path_matcher = "application"

  }
  path_matcher {
    name            = "application"
    default_service = google_compute_region_backend_service.backend.id

  }
}

resource "google_compute_region_target_https_proxy" "https" {
  project                          = var.project_id
  name                             = "${var.name}-https-proxy"
  region                           = var.region
  url_map                          = google_compute_region_url_map.https.id
  certificate_manager_certificates = [google_certificate_manager_certificate.this.id]
  ssl_policy                       = google_compute_region_ssl_policy.https.id
  http_keep_alive_timeout_sec      = 120
}

resource "google_compute_address" "edge" {
  project      = var.project_id
  name         = "${var.name}-edge-ip"
  region       = var.region
  address_type = "EXTERNAL"
  network_tier = "STANDARD"
}

resource "google_compute_forwarding_rule" "https" {
  project               = var.project_id
  name                  = "${var.name}-https"
  region                = var.region
  ip_protocol           = "TCP"
  load_balancing_scheme = "EXTERNAL_MANAGED"
  network_tier          = "STANDARD"
  network               = var.network_id
  subnetwork            = var.frontend_subnet_id
  ip_address            = google_compute_address.edge.id
  port_range            = "443"
  target                = google_compute_region_target_https_proxy.https.id
  labels                = local.labels

  depends_on = [terraform_data.validation]
}

resource "google_dns_record_set" "application" {
  project      = var.project_id
  managed_zone = google_dns_managed_zone.public.name
  name         = "${var.domain}."
  type         = "A"
  ttl          = 300
  rrdatas      = [google_compute_address.edge.address]
}





