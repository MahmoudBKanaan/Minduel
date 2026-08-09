// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: e19b1eb4e9295c4a9664857744a4ea54ed58396d80c5182f868bd722eb79d64c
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
