package minduel.infrastructure.dammam_gate

import rego.v1

deny contains "Dammam commercial gate is not ready" if { input.status != "READY" }
deny contains "commercial access evidence missing" if { not input.required_evidence.commercial_access.evidence_id }
deny contains "legal transfer evidence missing" if { not input.required_evidence.legal_transfer_review.evidence_id }
deny contains "service availability evidence missing" if { count(input.required_evidence.final_service_availability.confirmed_services) == 0 }

deny contains "commercial access acceptance missing" if {
  input.status == "READY"
  not input.required_evidence.commercial_access.accepted_by
}
deny contains "legal acceptance missing" if {
  input.status == "READY"
  not input.required_evidence.legal_transfer_review.accepted_by
}
deny contains "service availability acceptance missing" if {
  input.status == "READY"
  not input.required_evidence.final_service_availability.accepted_by
}
