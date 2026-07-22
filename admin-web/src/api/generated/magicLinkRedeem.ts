// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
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
