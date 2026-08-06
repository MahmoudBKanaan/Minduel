// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
import type {ProviderLoginOnboardingState} from "./providerLogin";

export interface MagicLinkRedeemRequest {
  token: string;
  deviceId: string;
  deviceName: string;
}

export interface MagicLinkRedeemResponse {
  accountId: string;
  accessToken: string;
  accessTokenExpiresAt: string;
  refreshToken: string;
  sessionId: string;
  onboardingState: ProviderLoginOnboardingState;
}

export async function magicLinkRedeem(
  request: MagicLinkRedeemRequest,
  idempotencyKey: string,
  correlationId?: string,
): Promise<MagicLinkRedeemResponse> {
  const response = await fetch("/v1/auth/magic-link/redeem", {
    method: "POST",
    credentials: "omit",
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Idempotency-Key": idempotencyKey,
      ...(correlationId === undefined ? {} : {"X-Correlation-Id": correlationId}),
    },
    body: JSON.stringify(request),
  });
  if (!response.ok) throw new Error(`MagicLinkRedeem failed with status ${response.status}`);
  return (await response.json()) as MagicLinkRedeemResponse;
}
