// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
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
