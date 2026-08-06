package minduel.terraform.postgres
import rego.v1
test_secure if {
  result := deny with input as {"resource_changes": [{"type": "google_sql_database_instance", "change": {"after": {"database_version": "POSTGRES_18", "encryption_key_name": "kms", "settings": [{"availability_type": "REGIONAL", "ip_configuration": [{"ipv4_enabled": false}], "backup_configuration": [{"point_in_time_recovery_enabled": true}]}]}}}]}
  count(result) == 0
}
