// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: e19b1eb4e9295c4a9664857744a4ea54ed58396d80c5182f868bd722eb79d64c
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
