output "project_id" {
  description = "Managed or adopted project ID."
  value       = local.project_id
}

output "project_number" {
  description = "Numeric project identifier."
  value       = data.google_project.this.number
}

output "enabled_apis" {
  value = sort([for service in google_project_service.required : service.service])
}

output "budget_id" {
  value = google_billing_budget.project.id
}

output "cost_category_budget_ids" {
  value = { for category, budget in google_billing_budget.cost_category : category => budget.id







  }
}

output "audit_sink_writer_identity" {
  value = try(google_logging_project_sink.audit[0].writer_identity, null)
}





