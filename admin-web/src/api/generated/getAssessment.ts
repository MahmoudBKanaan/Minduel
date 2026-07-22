// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
export type AssessmentLanguage = "en" | "ar";
export interface AssessmentProgress {
  answeredItems: number;
  nextOrder: number | null;
  complete: boolean;
}
export interface AssessmentItem {
  id: string;
  order: number;
  wording: string;
  optionA: string;
  optionB: string;
}
export interface GetAssessmentResponse {
  assessmentVersionId: string;
  totalItems: 100;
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
