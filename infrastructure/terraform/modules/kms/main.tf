locals {
  key_categories = toset(["data", "backups", "logs", "signing"])
  labels = merge(var.labels, {
    application = "minduel"
    managed_by  = "terraform"
  })
}

resource "google_kms_key_ring" "this" {
  for_each = local.key_categories
  project  = var.project_id
  name     = "${var.name_prefix}-${each.key}"
  location = var.location
}

resource "google_kms_crypto_key" "this" {
  for_each = local.key_categories

  name                       = "${var.name_prefix}-${each.key}"
  key_ring                   = google_kms_key_ring.this[each.key].id
  purpose                    = each.key == "signing" ? "ASYMMETRIC_SIGN" : "ENCRYPT_DECRYPT"
  rotation_period            = each.key == "signing" ? null : var.rotation_period
  destroy_scheduled_duration = var.destroy_scheduled_duration
  labels                     = merge(local.labels, { data_purpose = each.key })

  version_template {
    algorithm        = each.key == "signing" ? "EC_SIGN_P256_SHA256" : "GOOGLE_SYMMETRIC_ENCRYPTION"
    protection_level = var.protection_level

  }

  lifecycle {

    prevent_destroy = true

  }
}

resource "google_kms_crypto_key_iam_member" "workload" {
  for_each      = var.access_bindings
  crypto_key_id = google_kms_crypto_key.this[each.value.key_category].id
  role          = each.value.role
  member        = each.value.member
}





