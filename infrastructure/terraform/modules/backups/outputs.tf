output "snapshot_policy_id" {
  value = google_compute_resource_policy.daily_snapshots.id
}
output "backup_vault_name" {
  value = google_storage_bucket.vault.name
}
output "restore_project_id" {
  value = google_project.restore.project_id
}
output "pitr_policy" {
  value = terraform_data.policy.output
}
output "protected_backup_buckets" {
  value = { for name, bucket in google_storage_bucket.protected_class : name => bucket.name }
}
output "backup_key_rotation_owner" {
  value = var.backup_key_rotation_owner
}





