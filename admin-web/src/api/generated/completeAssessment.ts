// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
export type AssessmentQualityState = "VALID" | "REVIEW_REQUIRED" | "RETAKE_REQUIRED";
export interface CompleteAssessmentRequest { assessmentVersionId: string; expectedRevision: number; }
export interface CompleteAssessmentResponse {
  vectorVersionId: string;
  qualityState: AssessmentQualityState;
  completedAt: string;
  matchingEligible: boolean;
}

export async function completeAssessment(
  request: CompleteAssessmentRequest,
  idempotencyKey: string,
  correlationId?: string,
): Promise<CompleteAssessmentResponse> {
  const headers: Record<string, string> = {
    "Content-Type": "application/json",
    "Idempotency-Key": idempotencyKey,
  };
  if (correlationId !== undefined) headers["X-Correlation-Id"] = correlationId;
  const response = await fetch("/v1/assessment/complete", {
    method: "POST",
    credentials: "include",
    headers,
    body: JSON.stringify(request),
  });
  if (!response.ok) throw new Error(`CompleteAssessment failed with status ${response.status}`);
  return (await response.json()) as CompleteAssessmentResponse;
}
