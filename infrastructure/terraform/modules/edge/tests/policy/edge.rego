package minduel.terraform.edge

import rego.v1

deny contains message if {
  resource := input.resource_changes[_]
  resource.type == "google_compute_forwarding_rule"
  resource.change.after.port_range != "443"
  message := "public edge forwarding rule must expose only TCP 443"
}

deny contains message if {
  resource := input.resource_changes[_]
  resource.type == "google_compute_region_ssl_policy"
  resource.change.after.min_tls_version != "TLS_1_2"
  message := "regional public edge must reject TLS older than 1.2"
}

deny contains message if {
  resource := input.resource_changes[_]
  resource.type == "google_compute_region_security_policy_rule"
  resource.change.after.priority == 1110
  resource.change.after.action != "rate_based_ban"
  message := "priority 1110 must enforce the per-IP rate-based ban after WAF evaluation"
}

deny contains message if {
  resource := input.resource_changes[_]
  resource.type == "google_compute_region_backend_service"
  not resource.change.after.security_policy
  message := "regional backend service must attach Cloud Armor"
}

deny contains message if {
  resource := input.resource_changes[_]
  resource.type == "google_certificate_manager_certificate"
  resource.change.after.self_managed
  message := "private certificate keys must not enter Terraform state"
}
