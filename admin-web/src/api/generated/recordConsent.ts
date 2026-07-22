// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
export type ConsentRecordDecision = "ACCEPT" | "WITHDRAW";
export type ConsentLanguage = "en" | "ar";
export interface RecordConsentRequest {
  consentType: string;
  policyVersion: string;
  decision: ConsentRecordDecision;
  language: ConsentLanguage;
  evidenceContext: string;
}
export interface RecordConsentResponse {
  consentId: string;
  consentType: string;
  decision: ConsentRecordDecision;
  effectiveAt: string;
}

export async function recordConsent(
  request: RecordConsentRequest,
  idempotencyKey: string,
  correlationId?: string,
): Promise<RecordConsentResponse> {
  const headers: Record<string, string> = {
    "Content-Type": "application/json",
    "Idempotency-Key": idempotencyKey,
  };
  if (correlationId !== undefined) headers["X-Correlation-Id"] = correlationId;
  const response = await fetch("/v1/consents", {
    method: "POST",
    credentials: "include",
    headers,
    body: JSON.stringify(request),
  });
  if (!response.ok) throw new Error(`RecordConsent failed with status ${response.status}`);
  return (await response.json()) as RecordConsentResponse;
}
