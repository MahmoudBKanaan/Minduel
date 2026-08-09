// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: e19b1eb4e9295c4a9664857744a4ea54ed58396d80c5182f868bd722eb79d64c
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
