// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: e19b1eb4e9295c4a9664857744a4ea54ed58396d80c5182f868bd722eb79d64c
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
