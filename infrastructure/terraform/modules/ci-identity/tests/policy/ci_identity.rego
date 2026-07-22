package minduel.terraform.ci_identity

import rego.v1

deny contains "service account keys are forbidden" if {
  resource := input.resource_changes[_]
  resource.type == "google_service_account_key"
}

deny contains "GitHub provider condition must bind repository ID" if {
  resource := input.resource_changes[_]
  resource.type == "google_iam_workload_identity_pool_provider"
  not contains(resource.change.after.attribute_condition, "repository_id")
}

deny contains "GitHub provider condition must bind owner ID" if {
  resource := input.resource_changes[_]
  resource.type == "google_iam_workload_identity_pool_provider"
  not contains(resource.change.after.attribute_condition, "repository_owner_id")
}

deny contains "primitive CI role forbidden" if {
  resource := input.resource_changes[_]
  resource.type == "google_project_iam_member"
  resource.change.after.role in {"roles/owner", "roles/editor"}
}
