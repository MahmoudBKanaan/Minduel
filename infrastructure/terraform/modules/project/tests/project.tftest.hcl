mock_provider "google" {
  mock_data "google_project" {
    defaults = { number = "123456789012"







    }















  }
}

variables {
  project_id            = "minduel-staging-001"
  project_name          = "Minduel Staging"
  create_project        = true
  organization_id       = "123456789012"
  billing_account_id    = "ABCDEF-123456-ABCDEF"
  environment           = "staging"
  owner                 = "platform"
  monthly_budget_amount = 1000
  cost_category_budgets = {
    compute = { amount = 250, services = ["services/COMPUTE"]







    }
    database = { amount = 200, services = ["services/DATABASE"]







    }
    redis = { amount = 100, services = ["services/REDIS"]







    }
    egress = { amount = 100, services = ["services/NETWORK"]







    }
    turn = { amount = 100, services = ["services/TURN"]







    }
    observability = { amount = 150, services = ["services/OBSERVABILITY"]







    }
    notifications = { amount = 100, services = ["services/NOTIFICATIONS"]







    }















  }
}

run "secure_project_plan" {
  command = plan

  assert {
    condition     = google_project.this[0].auto_create_network == false
    error_message = "The insecure default network must never be created."















  }
  assert {
    condition     = google_project.this[0].deletion_policy == "PREVENT"
    error_message = "Project deletion must be prevented."















  }
  assert {
    condition     = length(google_project_service.required) >= 10
    error_message = "The required API baseline is incomplete."















  }
  assert {
    condition     = length(google_project_iam_audit_config.all_services.audit_log_config) == 3
    error_message = "Admin Read, Data Read and Data Write audit logs are mandatory."















  }
  assert {
    condition     = length(google_billing_budget.project.threshold_rules) >= 2
    error_message = "Budget must have multiple alert thresholds."















  }
  assert {
    condition     = length(google_billing_budget.cost_category) == 7
    error_message = "Every required cost domain needs a monthly budget."















  }
  assert {
    condition     = alltrue([for budget in google_billing_budget.cost_category : contains([for rule in budget.threshold_rules : rule.spend_basis], "FORECASTED_SPEND")])
    error_message = "Every category requires a forecast-based anomaly alert."















  }
}

run "rejects_project_without_exactly_one_parent" {
  command = plan
  variables {
    organization_id = null
    folder_id       = null















  }
  expect_failures = [terraform_data.validation]
}





