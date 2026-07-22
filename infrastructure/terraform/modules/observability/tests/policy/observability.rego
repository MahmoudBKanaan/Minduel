package minduel.terraform.observability
import rego.v1
deny contains "telemetry bucket public access forbidden" if {
  r := input.resource_changes[_]
  r.type == "google_storage_bucket"
  r.change.after.public_access_prevention != "enforced"
}
deny contains "telemetry CMEK required" if {
  r := input.resource_changes[_]
  r.type == "google_storage_bucket"
  not r.change.after.encryption[0].default_kms_key_name
}
deny contains "regional logs CMEK required" if {
  r := input.resource_changes[_]
  r.type == "google_logging_project_bucket_config"
  not r.change.after.cmek_settings[0].kms_key_name
}
