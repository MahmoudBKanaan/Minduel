// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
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
