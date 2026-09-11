locals {
  labels = merge(var.labels, {
    application         = "minduel"
    data_classification = "security-restricted"
    managed_by          = "terraform"
  })
}

resource "google_secret_manager_secret" "this" {
  for_each  = var.secrets
  project   = var.project_id
  secret_id = each.key
  labels    = merge(local.labels, each.value.labels)

  replication {
    user_managed {
      replicas {
        location = var.location
        customer_managed_encryption {
          kms_key_name = var.kms_key_name















        }















      }















    }















  }

  dynamic "rotation" {
    for_each = each.value.rotation_period == null ? [] : [each.value]
    content {
      rotation_period    = rotation.value.rotation_period
      next_rotation_time = rotation.value.next_rotation_time















    }















  }

  dynamic "topics" {
    for_each = each.value.rotation_topic == null ? [] : [each.value.rotation_topic]
    content {
      name = topics.value
    }
  }

  version_destroy_ttl = each.value.version_destroy_ttl

  lifecycle {
    prevent_destroy = true
    precondition {
      condition = (
        (each.value.rotation_period == null) == (each.value.next_rotation_time == null) &&
        (each.value.rotation_period == null) == (each.value.rotation_topic == null)
      )
      error_message = "rotation_period, next_rotation_time and rotation_topic must be configured together."















    }















  }
}

resource "google_secret_manager_secret_iam_member" "workload" {
  for_each  = var.workload_access
  project   = var.project_id
  secret_id = google_secret_manager_secret.this[each.value.secret_id].secret_id
  role      = "roles/secretmanager.secretAccessor"
  member    = each.value.member
}





