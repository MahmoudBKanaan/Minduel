mock_provider "google" {}

variables {
  project_id             = "minduel-staging-001"
  name                   = "minduel-staging"
  region                 = "me-central2"
  proxy_only_subnet_cidr = "10.10.0.0/23"
  subnets = {
    application = { cidr = "10.10.16.0/20"







    }
    data = { cidr = "10.10.32.0/24"







    }
    media = { cidr = "10.10.48.0/20"







    }















  }
}

run "private_regional_network_plan" {
  command = plan

  assert {
    condition     = google_compute_network.this.auto_create_subnetworks == false
    error_message = "Auto-created subnetworks are forbidden."















  }
  assert {
    condition     = alltrue([for subnet in google_compute_subnetwork.workload : subnet.private_ip_google_access])
    error_message = "Every workload subnet requires Private Google Access."















  }
  assert {
    condition     = google_compute_subnetwork.proxy_only.purpose == "REGIONAL_MANAGED_PROXY"
    error_message = "Regional HTTPS load balancing requires a proxy-only subnet."















  }
  assert {
    condition     = google_compute_router_nat.this.nat_ip_allocate_option == "MANUAL_ONLY"
    error_message = "Cloud NAT must use stable explicitly managed addresses."















  }
  assert {
    condition     = google_compute_router_nat.this.log_config[0].filter == "ALL"
    error_message = "Cloud NAT flow logging must be complete."















  }
  assert {
    condition     = google_compute_firewall.deny_other_ingress.priority == 65534
    error_message = "A logged catch-all ingress deny is mandatory."















  }
  assert {
    condition     = google_service_networking_connection.private_services.service == "servicenetworking.googleapis.com"
    error_message = "Private Service Access is mandatory."















  }
}





