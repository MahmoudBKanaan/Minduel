// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
export type ProviderLoginProvider = "GOOGLE" | "PASSKEY";
export type ProviderLoginLanguage = "en" | "ar";
export type ProviderLoginOnboardingState =
  | "REQUIRES_POLICIES"
  | "REQUIRES_PROFILE"
  | "REQUIRES_ASSESSMENT"
  | "COMPLETE";

export interface ProviderLoginRequest {
  provider: ProviderLoginProvider;
  assertion: string;
  nonce: string;
  deviceId: string;
  deviceName: string;
  language: ProviderLoginLanguage;
}

export interface ProviderLoginResponse {
  accountId: string;
  accessToken: string;
  accessTokenExpiresAt: string;
  refreshToken: string;
  sessionId: string;
  onboardingState: ProviderLoginOnboardingState;
  requiredPolicyVersions: Record<string, string>;
}

export async function providerLogin(
  request: ProviderLoginRequest,
  idempotencyKey: string,
  correlationId?: string,
): Promise<ProviderLoginResponse> {
  const response = await fetch("/v1/auth/provider", {
    method: "POST",
    credentials: "omit",
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Idempotency-Key": idempotencyKey,
      ...(correlationId === undefined ? {} : {"X-Correlation-Id": correlationId}),
    },
    body: JSON.stringify(request),
  });
  if (!response.ok) throw new Error(`ProviderLogin failed with status ${response.status}`);
  return (await response.json()) as ProviderLoginResponse;
}
