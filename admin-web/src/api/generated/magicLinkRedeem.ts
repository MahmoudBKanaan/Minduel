// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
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
