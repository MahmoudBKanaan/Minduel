package minduel.infrastructure.terraform

import rego.v1

changes := [resource | resource := input.resource_changes[_]; resource.change.actions != ["delete"]]

deny contains sprintf("%s exposes a public database address", [resource.address]) if {
  resource := changes[_]
  resource.type == "google_sql_database_instance"
  resource.change.after.settings[0].ip_configuration[0].ipv4_enabled
}

deny contains sprintf("%s exposes a public Redis address", [resource.address]) if {
  resource := changes[_]
  resource.type in {"google_compute_instance", "google_compute_instance_template"}
  contains(lower(resource.address), "redis")
  count(resource.change.after.network_interface[0].access_config) > 0
}

deny contains sprintf("%s permits global admin ingress", [resource.address]) if {
  resource := changes[_]
  resource.type == "google_compute_firewall"
  contains(lower(resource.address), "admin")
  "0.0.0.0/0" in resource.change.after.source_ranges
}

deny contains sprintf("%s creates an unencrypted standalone disk", [resource.address]) if {
  resource := changes[_]
  resource.type == "google_compute_disk"
  count(resource.change.after.disk_encryption_key) == 0
}

deny contains sprintf("%s creates an unencrypted template disk", [resource.address]) if {
  resource := changes[_]
  resource.type == "google_compute_instance_template"
  some disk in resource.change.after.disk
  count(disk.disk_encryption_key) == 0
}

deny contains sprintf("%s creates an unencrypted instance boot disk", [resource.address]) if {
  resource := changes[_]
  resource.type == "google_compute_instance"
  not resource.change.after.boot_disk[0].kms_key_self_link
}

broad_roles := {
  "roles/owner", "roles/editor", "roles/iam.serviceAccountAdmin",
  "roles/iam.serviceAccountKeyAdmin", "roles/resourcemanager.projectIamAdmin",
}

deny contains sprintf("%s grants broad service-account role %s", [resource.address, resource.change.after.role]) if {
  resource := changes[_]
  resource.type in {"google_project_iam_member", "google_project_iam_binding", "google_service_account_iam_member"}
  resource.change.after.role in broad_roles
  member := resource.change.after.member
  startswith(member, "serviceAccount:")
}

deny contains sprintf("%s grants broad service-account role %s", [resource.address, resource.change.after.role]) if {
  resource := changes[_]
  resource.type == "google_project_iam_binding"
  resource.change.after.role in broad_roles
  some member in resource.change.after.members
  startswith(member, "serviceAccount:")
}

deny contains sprintf("%s uses an unpinned workload image", [resource.address]) if {
  resource := changes[_]
  resource.type in {"google_compute_instance", "google_compute_instance_template"}
  some component in {"app", "livekit", "turn", "redis", "admin"}
  contains(lower(resource.address), component)
  not regex.match("@sha256:[a-f0-9]{64}", resource.change.after.metadata_startup_script)
}

deny contains sprintf("%s is missing enabled backups", [resource.address]) if {
  resource := changes[_]
  resource.type == "google_sql_database_instance"
  not resource.change.after.settings[0].backup_configuration[0].enabled
}

deny contains sprintf("%s is missing point-in-time recovery", [resource.address]) if {
  resource := changes[_]
  resource.type == "google_sql_database_instance"
  not resource.change.after.settings[0].backup_configuration[0].point_in_time_recovery_enabled
}
