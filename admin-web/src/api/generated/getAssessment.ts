// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
export type AssessmentLanguage = "en" | "ar";
export interface AssessmentProgress {
  answeredItems: number;
  nextOrder: number | null;
  complete: boolean;
  serverRevision?: number;
  batchStartOrder: number;
  batchEndOrder: number;
  gameReady: boolean;
}
export interface AssessmentItem {
  id: string;
  order: number;
  wording: string;
  optionA: string;
  optionB: string;
  dimensionId: number;
  savedAnswer: -1 | 1 | null;
  contentLanguage: AssessmentLanguage;
}
export interface GetAssessmentResponse {
  assessmentVersionId: string;
  totalItems: 128;
  progress: AssessmentProgress;
  items: AssessmentItem[];
}

export async function getAssessment(
  language: AssessmentLanguage,
  correlationId?: string,
): Promise<GetAssessmentResponse> {
  const headers = correlationId === undefined ? {} : {"X-Correlation-Id": correlationId};
  const response = await fetch(`/v1/assessment/current?language=${encodeURIComponent(language)}`, {
    credentials: "include",
    headers,
  });
  if (!response.ok) throw new Error(`GetAssessment failed with status ${response.status}`);
  return (await response.json()) as GetAssessmentResponse;
}
