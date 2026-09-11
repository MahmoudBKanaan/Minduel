// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
export interface DeleteSessionRequest { sessionId: string; }
export interface DeleteSessionResponse { terminated: boolean; }

export async function deleteSession(
  request: DeleteSessionRequest,
  idempotencyKey: string,
  correlationId?: string,
): Promise<DeleteSessionResponse> {
  const headers: Record<string, string> = {"Idempotency-Key": idempotencyKey};
  if (correlationId !== undefined) headers["X-Correlation-Id"] = correlationId;
  const response = await fetch(`/v1/sessions/${encodeURIComponent(request.sessionId)}`, {
    method: "DELETE",
    credentials: "include",
    headers,
  });
  if (!response.ok) throw new Error(`DeleteSession failed with status ${response.status}`);
  return (await response.json()) as DeleteSessionResponse;
}
