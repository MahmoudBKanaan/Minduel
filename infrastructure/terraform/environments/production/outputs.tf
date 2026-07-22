output "region" {
  value = "me-central2"
}
output "application_zones" {
  value = var.application_zones
}
output "livekit_zones" {
  value = var.livekit_zones
}
output "turn_zones" {
  value = var.turn_zones
}
output "private_names" {
  value = { for name, record in google_dns_record_set.private : name => record.name }
}
output "public_names" {
  value = { for name, record in google_dns_record_set.public : name => record.name }
}
output "autoscaling_capacity" {
  value = var.autoscaling_capacity
}
output "release_workload_identity_provider" {
  value = module.release_ci_identity.workload_identity_provider
}
output "release_deployment_service_account" {
  value = module.release_ci_identity.service_account_email
}





