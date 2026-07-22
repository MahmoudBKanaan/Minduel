package minduel.infrastructure.dammam_gate

import rego.v1

test_pending_gate_denied if {
  count(deny with input as {"status": "NOT_READY", "required_evidence": {"commercial_access": {"evidence_id": null}, "legal_transfer_review": {"evidence_id": null}, "final_service_availability": {"confirmed_services": []}}}) == 4
}

test_complete_gate if {
  count(deny with input as {"status": "READY", "required_evidence": {
    "commercial_access": {"evidence_id": "EXT-2001", "accepted_by": "provider"},
    "legal_transfer_review": {"evidence_id": "EXT-2002", "accepted_by": "counsel"},
    "final_service_availability": {"confirmed_services": ["compute", "sql"], "accepted_by": "platform"}
  }}) == 0
}
