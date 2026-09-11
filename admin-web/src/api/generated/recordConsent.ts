// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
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
