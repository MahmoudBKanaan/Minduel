output "network_id" {
  value = google_compute_network.this.id
}
output "network_name" {
  value = google_compute_network.this.name
}
output "region" {
  value = var.region
}
output "subnet_ids" {
  value = { for key, subnet in google_compute_subnetwork.workload : key => subnet.id }
}
output "subnet_cidrs" {
  value = { for key, subnet in google_compute_subnetwork.workload : key => subnet.ip_cidr_range }
}
output "proxy_only_subnet_id" {
  value = google_compute_subnetwork.proxy_only.id
}
output "proxy_only_subnet_cidr" {
  value = google_compute_subnetwork.proxy_only.ip_cidr_range
}
output "nat_ip_addresses" {
  value = google_compute_address.nat[*].address
}
output "private_service_connection" {
  value = google_service_networking_connection.private_services.peering
}





