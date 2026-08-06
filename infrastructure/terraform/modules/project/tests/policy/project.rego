package minduel.terraform.project

import rego.v1

deny contains message if {
  resource := input.resource_changes[_]
  resource.type == "google_project"
  resource.change.after.auto_create_network != false
  message := "google_project must disable the default network"
}

deny contains message if {
  resource := input.resource_changes[_]
  resource.type == "google_project_iam_audit_config"
  count(resource.change.after.audit_log_config) != 3
  message := "project audit configuration must enable all three audit log classes"
}

deny contains message if {
  not budget_exists
  message := "a project budget is mandatory"
}

budget_exists if {
  some resource in input.resource_changes
  resource.type == "google_billing_budget"
}

deny contains "category budget requires forecast anomaly threshold" if {
  resource := input.resource_changes[_]
  resource.type == "google_billing_budget"
  contains(resource.change.after.display_name, "-compute")
  not has_forecast_threshold(resource)
}

has_forecast_threshold(resource) if {
  some rule in resource.change.after.threshold_rules
  rule.spend_basis == "FORECASTED_SPEND"
}
