// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
export type AffinitySummaryLanguage = "en" | "ar";
export type AffinityConfidenceBand = "LOW" | "MEDIUM" | "HIGH";
export interface AffinitySummarySection { id: string; title: string; body: string; }
export interface GetAffinitySummaryResponse {
  vectorVersionId: string;
  summarySections: AffinitySummarySection[];
  confidenceBand: AffinityConfidenceBand;
  qualityNotice: string;
  matchingUse: boolean;
  retakeAllowedAt: string | null;
}

export async function getAffinitySummary(
  language: AffinitySummaryLanguage,
  correlationId?: string,
): Promise<GetAffinitySummaryResponse> {
  const headers = correlationId === undefined ? {} : {"X-Correlation-Id": correlationId};
  const response = await fetch(`/v1/affinity/summary?language=${encodeURIComponent(language)}`, {
    credentials: "include",
    headers,
  });
  if (!response.ok) throw new Error(`GetAffinitySummary failed with status ${response.status}`);
  return (await response.json()) as GetAffinitySummaryResponse;
}
