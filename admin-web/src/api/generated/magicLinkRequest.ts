// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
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
