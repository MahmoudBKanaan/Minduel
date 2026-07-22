output "secret_ids" {
  value = { for name, secret in google_secret_manager_secret.this : name => secret.secret_id







  }
}
output "secret_resource_ids" {
  value = { for name, secret in google_secret_manager_secret.this : name => secret.id







  }
}
output "access_grant_ids" {
  value = { for name, grant in google_secret_manager_secret_iam_member.workload : name => grant.id







  }
}





