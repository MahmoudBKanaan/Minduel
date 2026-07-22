package minduel.terraform.postgres
import rego.v1
deny contains "PostgreSQL 18 required" if { r := input.resource_changes[_]; r.type == "google_sql_database_instance"; r.change.after.database_version != "POSTGRES_18" }
deny contains "regional HA required" if { r := input.resource_changes[_]; r.type == "google_sql_database_instance"; r.change.after.settings[0].availability_type != "REGIONAL" }
deny contains "public IPv4 forbidden" if { r := input.resource_changes[_]; r.type == "google_sql_database_instance"; r.change.after.settings[0].ip_configuration[0].ipv4_enabled }
deny contains "PITR required" if { r := input.resource_changes[_]; r.type == "google_sql_database_instance"; not r.change.after.settings[0].backup_configuration[0].point_in_time_recovery_enabled }
deny contains "CMEK required" if { r := input.resource_changes[_]; r.type == "google_sql_database_instance"; not r.change.after.encryption_key_name }
