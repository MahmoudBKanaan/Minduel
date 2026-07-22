// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
export type PolicyLanguage = "en" | "ar";
export type PolicyType = "TERMS" | "PRIVACY_NOTICE" | "COMMUNITY_RULES";
export interface PolicyDocument {
  type: PolicyType;
  version: string;
  title: string;
  body: string;
  mandatory: boolean;
  publishedAt: string;
  hash: string;
}
export interface ListPoliciesResponse { policies: PolicyDocument[]; }

export async function listPolicies(
  language: PolicyLanguage,
  correlationId?: string,
): Promise<ListPoliciesResponse> {
  const headers = correlationId === undefined ? {} : {"X-Correlation-Id": correlationId};
  const response = await fetch(`/v1/policies?language=${encodeURIComponent(language)}`, {
    credentials: "include",
    headers,
  });
  if (!response.ok) throw new Error(`ListPolicies failed with status ${response.status}`);
  return (await response.json()) as ListPoliciesResponse;
}
