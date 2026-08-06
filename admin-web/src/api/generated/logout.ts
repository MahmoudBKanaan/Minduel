// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
export interface LogoutRequest { sessionId: string; }
export interface LogoutResponse { loggedOut: boolean; }

export async function logout(
  request: LogoutRequest,
  idempotencyKey: string,
  correlationId?: string,
): Promise<LogoutResponse> {
  const response = await fetch("/v1/auth/logout", {
    method: "POST",
    credentials: "include",
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Idempotency-Key": idempotencyKey,
      ...(correlationId === undefined ? {} : {"X-Correlation-Id": correlationId}),
    },
    body: JSON.stringify(request),
  });
  if (!response.ok) throw new Error(`Logout failed with status ${response.status}`);
  return (await response.json()) as LogoutResponse;
}
