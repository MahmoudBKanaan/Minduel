// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
import type {AssessmentProgress} from "./getAssessment";

export interface SaveAssessmentResponseRequest {
  itemId: string;
  assessmentVersionId: string;
  answer: -1 | 1;
  clientRevision: number;
}
export interface SaveAssessmentResponseResponse {
  itemId: string;
  answer: -1 | 1;
  savedAt: string;
  serverRevision: number;
  progress: AssessmentProgress;
}

export async function saveAssessmentResponse(
  request: SaveAssessmentResponseRequest,
  idempotencyKey: string,
  correlationId?: string,
): Promise<SaveAssessmentResponseResponse> {
  const headers: Record<string, string> = {
    "Content-Type": "application/json",
    "Idempotency-Key": idempotencyKey,
  };
  if (correlationId !== undefined) headers["X-Correlation-Id"] = correlationId;
  const response = await fetch(`/v1/assessment/responses/${encodeURIComponent(request.itemId)}`, {
    method: "PUT",
    credentials: "include",
    headers,
    body: JSON.stringify({
      assessmentVersionId: request.assessmentVersionId,
      answer: request.answer,
      clientRevision: request.clientRevision,
    }),
  });
  if (!response.ok) throw new Error(`SaveAssessmentResponse failed with status ${response.status}`);
  return (await response.json()) as SaveAssessmentResponseResponse;
}
