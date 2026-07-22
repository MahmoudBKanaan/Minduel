# Minduel Google Cloud project module

Creates or adopts one environment project, disables the default network on creation, applies mandatory
governance labels, enables an explicit API set, enables Admin/Data Read/Data Write audit logs, optionally
exports audit logs to an approved destination, and creates a monthly budget with multiple alerts.

The caller must supply exactly one organization or folder parent when creating a project. Production
state must use an encrypted, access-controlled, versioned remote backend outside this module. The audit
sink destination and its writer IAM grant are intentionally owned by the central logging module/project;
the returned writer identity must receive only the destination-specific writer role.

Provider baseline: Terraform 1.15.5 and `hashicorp/google` 7.39.0. Changing either requires the controlled
dependency upgrade process and compatibility evidence.

```hcl
module "project" {
  source                = "../../modules/project"
  project_id            = "minduel-staging-001"
  project_name          = "Minduel Staging"
  organization_id       = "123456789012"
  billing_account_id    = var.billing_account_id
  environment           = "staging"
  owner                 = "platform"
  monthly_budget_amount = 1000
  audit_log_sink_destination = "logging.googleapis.com/projects/audit-project/locations/me-central2/buckets/minduel-audit"
}
```
# Cost controls

The module requires separate monthly budgets for compute, database, Redis, egress, TURN, observability and
notification services. Each category pages at current-spend thresholds and raises a forecast-based anomaly
alert before expected month-end overspend. Billing service IDs must be supplied from the controlled billing
catalogue because provider service identifiers are account-specific.
