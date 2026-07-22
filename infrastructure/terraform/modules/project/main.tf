locals {
  parent_count = (var.organization_id == null ? 0 : 1) + (var.folder_id == null ? 0 : 1)
  project_id   = var.project_id
  labels = merge(var.labels, {
    application         = "minduel"
    environment         = var.environment
    owner               = var.owner
    data_classification = var.data_classification
    managed_by          = "terraform"
  })
}

resource "terraform_data" "validation" {
  lifecycle {
    precondition {
      condition     = !var.create_project || local.parent_count == 1
      error_message = "Exactly one of organization_id or folder_id is required when create_project is true."



    }
    precondition {
      condition     = !contains(keys(var.labels), "managed_by")
      error_message = "Reserved governance labels cannot be overridden."



    }

  }
}

resource "google_project" "this" {
  count               = var.create_project ? 1 : 0
  project_id          = var.project_id
  name                = var.project_name
  billing_account     = var.billing_account_id
  org_id              = var.organization_id
  folder_id           = var.folder_id
  labels              = local.labels
  auto_create_network = false
  deletion_policy     = "PREVENT"

  depends_on = [terraform_data.validation]
}

data "google_project" "this" {
  project_id = local.project_id
  depends_on = [google_project.this]
}

resource "google_project_service" "required" {
  for_each                   = var.enabled_apis
  project                    = local.project_id
  service                    = each.value
  disable_on_destroy         = false
  disable_dependent_services = false

  timeouts {
    create = "30m"
    update = "40m"

  }

  depends_on = [google_project.this]
}

resource "google_project_iam_audit_config" "all_services" {
  project = local.project_id
  service = "allServices"

  audit_log_config {

    log_type = "ADMIN_READ"

  }
  audit_log_config {
    log_type = "DATA_READ"
  }
  audit_log_config {
    log_type = "DATA_WRITE"
  }

  depends_on = [google_project_service.required]
}

resource "google_logging_project_sink" "audit" {
  count                  = var.audit_log_sink_destination == null ? 0 : 1
  project                = local.project_id
  name                   = "minduel-${var.environment}-audit"
  destination            = var.audit_log_sink_destination
  filter                 = var.audit_log_retention_filter
  unique_writer_identity = true

  depends_on = [google_project_iam_audit_config.all_services]
}

resource "google_billing_budget" "project" {
  billing_account = var.billing_account_id
  display_name    = "minduel-${var.environment}-${local.project_id}"

  amount {
    specified_amount {
      currency_code = var.budget_currency_code
      units         = tostring(floor(var.monthly_budget_amount))
      nanos         = floor((var.monthly_budget_amount - floor(var.monthly_budget_amount)) * 1000000000)



    }

  }

  budget_filter {
    projects               = ["projects/${data.google_project.this.number}"]
    calendar_period        = "MONTH"
    credit_types_treatment = "INCLUDE_ALL_CREDITS"

  }

  dynamic "threshold_rules" {
    for_each = var.budget_thresholds
    content {
      threshold_percent = threshold_rules.value
      spend_basis       = "CURRENT_SPEND"



    }

  }

  all_updates_rule {
    monitoring_notification_channels = var.budget_notification_channels
    disable_default_iam_recipients   = false

  }

  depends_on = [google_project_service.required]
}

resource "google_billing_budget" "cost_category" {
  for_each        = var.cost_category_budgets
  billing_account = var.billing_account_id
  display_name    = "minduel-${var.environment}-${each.key}"

  amount {
    specified_amount {
      currency_code = var.budget_currency_code
      units         = tostring(floor(each.value.amount))
      nanos         = floor((each.value.amount - floor(each.value.amount)) * 1000000000)



    }

  }

  budget_filter {
    projects               = ["projects/${data.google_project.this.number}"]
    services               = sort(tolist(each.value.services))
    calendar_period        = "MONTH"
    credit_types_treatment = "INCLUDE_ALL_CREDITS"

  }

  threshold_rules {
    threshold_percent = 0.5
    spend_basis       = "CURRENT_SPEND"

  }
  threshold_rules {
    threshold_percent = 0.8
    spend_basis       = "CURRENT_SPEND"

  }
  threshold_rules {
    threshold_percent = 1.0
    spend_basis       = "FORECASTED_SPEND"

  }

  all_updates_rule {
    monitoring_notification_channels = var.budget_notification_channels
    disable_default_iam_recipients   = true

  }

  depends_on = [google_project_service.required]
}





