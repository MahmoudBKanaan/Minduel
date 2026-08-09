output "smoke_url" {
  value = "http://${google_compute_instance.test.network_interface[0].access_config[0].nat_ip}:9000/actuator/health/readiness"
}
output "ephemeral_name" {
  value = local.name
}





