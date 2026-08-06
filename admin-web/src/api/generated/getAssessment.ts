// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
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
