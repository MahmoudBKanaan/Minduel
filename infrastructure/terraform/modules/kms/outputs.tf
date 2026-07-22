output "key_ring_ids" {
  value = { for category, ring in google_kms_key_ring.this : category => ring.id







  }
}
output "crypto_key_ids" {
  value = { for category, key in google_kms_crypto_key.this : category => key.id







  }
}
output "signing_public_key_reference" {
  value = google_kms_crypto_key.this["signing"].id
}





