output "environment" {
  value = "staging"
}
output "project_id" {
  value = var.project_id
}
output "backend_image" {
  value = var.backend_image
}
output "admin_image" {
  value = var.admin_image
}
output "app_instance_group" {
  value = module.app.instance_group
}
output "admin_instance_group" {
  value = module.admin.instance_group
}





