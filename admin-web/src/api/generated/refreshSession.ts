// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
export interface RefreshSessionRequest {
  refreshToken: string;
  deviceId: string;
}

export interface RefreshSessionResponse {
  accessToken: string;
  accessTokenExpiresAt: string;
  refreshToken: string;
  sessionId: string;
}

export async function refreshSession(
  request: RefreshSessionRequest,
  idempotencyKey: string,
  correlationId?: string,
): Promise<RefreshSessionResponse> {
  const response = await fetch("/v1/auth/refresh", {
    method: "POST",
    credentials: "omit",
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Idempotency-Key": idempotencyKey,
      ...(correlationId === undefined ? {} : {"X-Correlation-Id": correlationId}),
    },
    body: JSON.stringify(request),
  });
  if (!response.ok) throw new Error(`RefreshSession failed with status ${response.status}`);
  return (await response.json()) as RefreshSessionResponse;
}
