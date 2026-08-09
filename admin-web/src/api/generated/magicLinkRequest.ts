// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: e19b1eb4e9295c4a9664857744a4ea54ed58396d80c5182f868bd722eb79d64c
export type MagicLinkLanguage = "en" | "ar";

export interface MagicLinkRequestRequest {
  email: string;
  language: MagicLinkLanguage;
  redirectNonce: string;
}

export interface MagicLinkRequestResponse {
  accepted: boolean;
  cooldownSeconds: number;
}

export async function magicLinkRequest(
  request: MagicLinkRequestRequest,
  idempotencyKey: string,
  correlationId?: string,
): Promise<MagicLinkRequestResponse> {
  const response = await fetch("/v1/auth/magic-link", {
    method: "POST",
    credentials: "omit",
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Idempotency-Key": idempotencyKey,
      ...(correlationId === undefined ? {} : {"X-Correlation-Id": correlationId}),
    },
    body: JSON.stringify(request),
  });
  if (!response.ok) throw new Error(`MagicLinkRequest failed with status ${response.status}`);
  return (await response.json()) as MagicLinkRequestResponse;
}
