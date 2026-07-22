package minduel.terraform.secrets

import rego.v1

deny contains "automatic Secret Manager replication forbidden" if {
  resource := input.resource_changes[_]
  resource.type == "google_secret_manager_secret"
  count(resource.change.after.replication[0].user_managed) == 0
}

deny contains "Secret Manager CMEK required" if {
  resource := input.resource_changes[_]
  resource.type == "google_secret_manager_secret"
  not resource.change.after.replication[0].user_managed[0].replicas[0].customer_managed_encryption[0].kms_key_name
}

deny contains "secret administrative workload role forbidden" if {
  resource := input.resource_changes[_]
  resource.type == "google_secret_manager_secret_iam_member"
  resource.change.after.role != "roles/secretmanager.secretAccessor"
}
